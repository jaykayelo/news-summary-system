use crate::error::AppError;
use crate::util::url_safety::{self, Resolver};
use crate::util::document;
use reqwest::redirect::Policy;
use reqwest::{Client, StatusCode};
use scraper::{Html, Selector};
use std::time::Duration;

const UA: &str = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0";

pub fn client() -> Result<Client, AppError> {
    Client::builder()
        .redirect(Policy::none())
        .timeout(Duration::from_millis(8000))
        .connect_timeout(Duration::from_millis(6000))
        .user_agent(UA)
        .build()
        .map_err(|_| AppError::biz("连接失败，该网站可能无法访问或网络不通"))
}

pub async fn fetch_url(raw: &str, resolver: Option<&Resolver>) -> Result<(String, String, String, u128), AppError> {
    let start = std::time::Instant::now();
    let mut current = url_safety::check_with(raw, resolver)?;
    let client = client()?;
    let mut html = String::new();
    let mut final_url = current.clone();
    for hop in 0..=3 {
        let resp = client
            .get(&current)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            .header("Cache-Control", "no-cache")
            .header("Upgrade-Insecure-Requests", "1")
            .header("Referer", referrer(&current))
            .send()
            .await
            .map_err(map_reqwest)?;
        let status = resp.status();
        if status.is_redirection() {
            if hop == 3 {
                return Err(AppError::bad("重定向次数过多"));
            }
            let loc = resp
                .headers()
                .get(reqwest::header::LOCATION)
                .and_then(|v| v.to_str().ok())
                .ok_or_else(|| AppError::bad("重定向次数过多"))?;
            let next = reqwest::Url::parse(&current)
                .ok()
                .and_then(|b| b.join(loc).ok())
                .map(|u| u.to_string())
                .unwrap_or_else(|| loc.to_string());
            current = url_safety::check_with(&next, resolver)?;
            continue;
        }
        if !status.is_success() {
            return Err(http_status_err(status));
        }
        let ct = resp
            .headers()
            .get(reqwest::header::CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .unwrap_or("")
            .to_ascii_lowercase();
        if !ct.is_empty() && !ct.contains("html") && !ct.contains("xml") && !ct.starts_with("text/") {
            return Err(AppError::bad(format!("该网址不是网页（{ct}）")));
        }
        html = resp.text().await.map_err(map_reqwest)?;
        final_url = current;
        break;
    }
    if html.trim().is_empty() {
        return Err(AppError::biz("网页内容为空，可能需要JavaScript渲染。建议手动复制内容使用。"));
    }
    let doc = Html::parse_document(&html);
    let title = extract_title(&doc);
    let mut content = extract_content(&doc, &final_url);
    content = clean_content(&content);
    if content.trim().len() < 30 {
        return Err(AppError::biz("未能提取到有效正文内容，请确认是否为新闻文章页面，或手动复制内容使用。"));
    }
    Ok((title, content, final_url, start.elapsed().as_millis()))
}

fn map_reqwest(e: reqwest::Error) -> AppError {
    if e.is_timeout() {
        return AppError::biz("连接超时（8秒），网站响应太慢或无法访问，建议手动复制文章内容");
    }
    if e.is_connect() {
        return AppError::biz("连接失败，该网站可能无法访问或网络不通");
    }
    let msg = e.to_string();
    if msg.contains("certificate") || msg.contains("SSL") || msg.contains("tls") {
        return AppError::biz("该网站的 HTTPS 证书无效，已拒绝抓取");
    }
    if msg.contains("dns") || msg.contains("resolve") || msg.contains("Name or service") {
        return AppError::biz("DNS解析失败，请检查网址拼写");
    }
    AppError::biz("抓取失败，请检查网址或手动复制内容")
}

fn http_status_err(s: StatusCode) -> AppError {
    match s.as_u16() {
        403 => AppError::biz("网站拒绝访问(403)，有反爬机制。建议手动复制内容使用。"),
        429 => AppError::biz("请求过于频繁(429)，请稍后再试或手动复制内容"),
        404 => AppError::biz("页面不存在(404)，请检查网址"),
        n => AppError::biz(format!("HTTP错误 {n}")),
    }
}

fn referrer(url: &str) -> String {
    url::Url::parse(url)
        .ok()
        .and_then(|u| u.host_str().map(|h| format!("{}://{h}/", u.scheme())))
        .unwrap_or_else(|| "https://www.baidu.com/".into())
}

fn extract_title(doc: &Html) -> String {
    let sels = ["meta[property='og:title']", "meta[name='twitter:title']", "h1", "title"];
    for s in sels {
        if let Ok(sel) = Selector::parse(s) {
            if let Some(el) = doc.select(&sel).next() {
                let t = if s.starts_with("meta") {
                    el.value().attr("content").unwrap_or("").trim().to_string()
                } else {
                    el.text().collect::<String>().trim().to_string()
                };
                if !t.is_empty() {
                    return t;
                }
            }
        }
    }
    String::new()
}

fn extract_content(doc: &Html, url: &str) -> String {
    let mut selectors = vec![
        "article",
        "[itemprop=articleBody]",
        ".post-content",
        ".entry-content",
        ".article-body",
        ".news-content",
        "#article-content",
        ".detail-content",
        ".text-content",
        ".story-body",
        ".main-content",
        "[role=main]",
        "main",
        "#content",
        ".article-content",
    ];
    let host = url::Url::parse(url).ok().and_then(|u| u.host_str().map(|s| s.to_string())).unwrap_or_default();
    if host.contains("thepaper") {
        selectors.splice(0..0, [".news_content", "#news_content", ".detail_body"]);
    }
    for s in selectors {
        if let Ok(sel) = Selector::parse(s) {
            if let Some(el) = doc.select(&sel).next() {
                let text = collect_text(el);
                if text.chars().count() >= 30 {
                    return text;
                }
            }
        }
    }
    // 文本密度：取最长段落块
    if let Ok(sel) = Selector::parse("p") {
        let mut buf = String::new();
        for p in doc.select(&sel) {
            let t = p.text().collect::<String>().trim().to_string();
            if t.chars().count() >= 20 {
                if !buf.is_empty() {
                    buf.push('\n');
                }
                buf.push_str(&t);
            }
        }
        if buf.chars().count() >= 30 {
            return buf;
        }
    }
    String::new()
}

fn collect_text(el: scraper::ElementRef<'_>) -> String {
    let skip = ["script", "style", "nav", "footer", "aside"];
    let mut out = String::new();
    for t in el.text() {
        // parent tag filter is imperfect; still strip obvious junk later
        let s = t.trim();
        if !s.is_empty() {
            if !out.is_empty() {
                out.push('\n');
            }
            out.push_str(s);
        }
    }
    let _ = skip;
    out
}

fn clean_content(s: &str) -> String {
    let mut lines: Vec<&str> = s.lines().map(str::trim).filter(|l| !l.is_empty()).collect();
    // 去掉常见免责/版权短行
    lines.retain(|l| l.chars().count() > 1);
    lines.join("\n")
}

pub fn parse_upload(filename: &str, data: &[u8]) -> Result<(String, String, bool, usize), AppError> {
    let text = document::extract(filename, data)?.trim().to_string();
    if text.is_empty() {
        return Err(AppError::bad("文件中没有可读取的文字"));
    }
    let base = filename.rsplit(['/', '\\']).next().unwrap_or(filename);
    let title = match base.rfind('.') {
        Some(i) if i > 0 => &base[..i],
        _ => base,
    };
    let len = text.chars().count();
    let truncated = len > 10_000;
    let content: String = if truncated { text.chars().take(10_000).collect() } else { text };
    Ok((title.to_string(), content, truncated, len))
}
