package com.summary.controller;

import com.summary.common.Result;
import com.summary.util.DocumentTextExtractor;
import com.summary.util.UrlSafety;
import org.jsoup.Connection;
import org.springframework.web.multipart.MultipartFile;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.TextNode;
import org.jsoup.safety.Safelist;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 网页内容抓取控制器（优化版）
 *
 * <p>多策略抓取：智能超时、反爬绕过、站点专属规则、文本密度算法
 */
@RestController
@RequestMapping("/fetch")
public class FetchController {

    private static final Logger logger = LoggerFactory.getLogger(FetchController.class);

    /** 连接超时 6秒，读取超时 8秒 */
    private static final int CONNECT_TIMEOUT = 6000;
    private static final int READ_TIMEOUT = 8000;

    /** 各大新闻站点的正文选择器（优先级从高到低） */
    private static final Map<String, String[]> SITE_SELECTORS = new HashMap<>();
    static {
        SITE_SELECTORS.put("xinhuanet", new String[]{".detail-content", "#detail", "#content", "article"});
        SITE_SELECTORS.put("people.com.cn", new String[]{".paper_box", ".box_con", "#rwb_zw", "div.rm_txt_con", "article"});
        SITE_SELECTORS.put("cctv", new String[]{".content_area", "#content_body", ".article-content", "#article_content"});
        SITE_SELECTORS.put("thepaper", new String[]{".news_content", "#news_content", ".detail_body", "article"});
        SITE_SELECTORS.put("163.com", new String[]{"#content", ".post_text", ".post_body", "article"});
        SITE_SELECTORS.put("qq.com", new String[]{".content-article", "#Cnt-Article-Content", ".text", "article"});
        SITE_SELECTORS.put("sina.com.cn", new String[]{".article-content", "#artibody", ".article", "article"});
        SITE_SELECTORS.put("sohu.com", new String[]{".article-text", "#article-container", ".content", "article"});
        SITE_SELECTORS.put("ifeng.com", new String[]{".main-content", "#main_content", ".article-content", "article"});
        SITE_SELECTORS.put("36kr.com", new String[]{".article-content", ".detail-content", ".common-width", "article"});
        SITE_SELECTORS.put("zhihu.com", new String[]{".Post-RichTextContainer", ".RichText", "article"});
        SITE_SELECTORS.put("csdn.net", new String[]{"#article_content", ".blog-content-body", "article"});
        SITE_SELECTORS.put("toutiao.com", new String[]{".article-content", "#article-content", "article"});
        // ===== 英文新闻站点 =====
        SITE_SELECTORS.put("chinadaily", new String[]{"#Content", ".article-content", "#article", "#StoryBody", "article", "#body"});
        SITE_SELECTORS.put("bbc.com", new String[]{"#main-content", "article", "[data-component=text-block]", ".text-block"});
        SITE_SELECTORS.put("cnn.com", new String[]{"#article-body", ".article__content", "article", ".l-container"});
        SITE_SELECTORS.put("reuters.com", new String[]{"[data-testid=paragraph]", "article", ".ArticleBodyWrapper"});
        SITE_SELECTORS.put("nytimes.com", new String[]{"section[name=articleBody]", "article", ".story-content"});
        SITE_SELECTORS.put("theguardian.com", new String[]{"[data-gu-name=body]", "article", ".content__body-column"});
        SITE_SELECTORS.put("wsj.com", new String[]{"[data-fragment-type=story]", "article", ".wsj-article-body"});
        SITE_SELECTORS.put("apnews.com", new String[]{"[data-key=article-body]", "article", ".Article"});
        SITE_SELECTORS.put("npr.org", new String[]{"[data-testid=story-text]", "article", ".storytext"});
        SITE_SELECTORS.put("aljazeera.com", new String[]{"[data-embed-type=content]", "article", ".wysiwyg--article-body"});
    }

    /** 通用高优先级选择器 */
    private static final String[] GENERIC_SELECTORS = {
        "article", "[itemprop=articleBody]", ".post-content", ".entry-content",
        ".article-body", ".news-content", "#article-content", ".detail-content",
        ".text-content", ".story-body", ".main-content", "[role=main]", "main"
    };


    @PostMapping("/url")
    public Result<?> fetchUrlContent(@RequestBody Map<String, String> body) {
        String url = body.get("url");
        if (url == null || url.trim().isEmpty()) {
            return Result.error("网址不能为空");
        }

        try {
            url = UrlSafety.check(url);
        } catch (IllegalArgumentException e) {
            return Result.badRequest(e.getMessage());
        }

        long startTime = System.currentTimeMillis();
        logger.info("[Fetch] 开始抓取: {}", url);

        try {
            // ===== 策略1：标准抓取（带完整浏览器伪装） =====
            Document doc = fetchWithJsoup(url);
            if (doc == null) {
                return Result.error("连接失败，该网站可能无法访问或网络不通");
            }

            // 检测空壳页面
            String bodyHtml = doc.body().html();
            if (bodyHtml == null || bodyHtml.trim().isEmpty()) {
                return Result.error("网页内容为空，可能需要JavaScript渲染。建议手动复制内容使用。");
            }

            // 提取标题
            String title = extractTitle(doc);

            // 提取正文（多策略）
            String content = extractContentSmart(doc, url);

            if (content == null || content.trim().isEmpty() || content.length() < 30) {
                return Result.error("未能提取到有效正文内容，请确认是否为新闻文章页面，或手动复制内容使用。");
            }

            // 清理
            content = cleanContent(content);

            long cost = System.currentTimeMillis() - startTime;
            logger.info("[Fetch] 抓取成功: {} ({}字, {}ms)", title, content.length(), cost);

            Map<String, Object> result = new HashMap<>();
            result.put("title", title);
            result.put("content", content);
            result.put("url", url);
            result.put("costMs", cost);
            return Result.success(result);

        } catch (java.net.SocketTimeoutException e) {
            logger.warn("[Fetch] 超时: {}", url);
            return Result.error("连接超时（8秒），网站响应太慢或无法访问，建议手动复制文章内容");
        } catch (org.jsoup.HttpStatusException e) {
            int code = e.getStatusCode();
            logger.warn("[Fetch] HTTP {}: {}", code, url);
            if (code == 403) return Result.error("网站拒绝访问(403)，有反爬机制。建议手动复制内容使用。");
            if (code == 429) return Result.error("请求过于频繁(429)，请稍后再试或手动复制内容");
            if (code == 404) return Result.error("页面不存在(404)，请检查网址");
            return Result.error("HTTP错误 " + code);
        } catch (IllegalArgumentException e) {
            return Result.badRequest(e.getMessage());
        } catch (javax.net.ssl.SSLException e) {
            return Result.error("该网站的 HTTPS 证书无效，已拒绝抓取");
        } catch (java.net.UnknownHostException e) {
            return Result.error("DNS解析失败，请检查网址拼写");
        } catch (Exception e) {
            logger.error("[Fetch] 异常: {} - {}", url, e.getMessage());
            return Result.error("抓取失败，请检查网址或手动复制内容");
        }
    }

    /**
     * 带完整浏览器伪装的 Jsoup 连接
     */
    /** 最多跟随 3 次重定向，每一跳都重新做内网校验；证书校验保持 JDK 默认（开启） */
    private Document fetchWithJsoup(String url) throws Exception {
        String current = url;
        for (int hop = 0; hop <= 3; hop++) {
            Connection.Response resp = Jsoup.connect(current)
                    .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 Edg/131.0.0.0")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                    .header("Cache-Control", "no-cache")
                    .header("Upgrade-Insecure-Requests", "1")
                    .referrer(getReferrer(current))
                    .followRedirects(false)
                    .ignoreHttpErrors(false)
                    .maxBodySize(5 * 1024 * 1024)
                    .timeout(READ_TIMEOUT)
                    .execute();
            int code = resp.statusCode();
            if (code >= 300 && code < 400 && resp.hasHeader("Location")) {
                String next = new java.net.URL(new java.net.URL(current), resp.header("Location")).toString();
                current = UrlSafety.check(next);
                continue;
            }
            String ct = resp.contentType();
            if (ct != null && !ct.toLowerCase().contains("html") && !ct.toLowerCase().contains("xml") && !ct.toLowerCase().startsWith("text/")) {
                throw new IllegalArgumentException("该网址不是网页（" + ct + "）");
            }
            return resp.parse();
        }
        throw new IllegalArgumentException("重定向次数过多");
    }

    /**
     * 上传 .txt / .docx，返回纯文本与标题（文件名去扩展名）
     */
    @PostMapping("/file")
    public Result<?> uploadFile(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) return Result.badRequest("请选择文件");
        if (file.getSize() > 5L * 1024 * 1024) return Result.badRequest("文件不能超过5MB");
        try {
            String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
            String text = DocumentTextExtractor.extract(name, file.getBytes()).trim();
            if (text.isEmpty()) return Result.badRequest("文件中没有可读取的文字");
            String base = name.replaceAll("^.*[\\\\/]", "");
            int dot = base.lastIndexOf('.');
            Map<String, Object> result = new HashMap<>();
            result.put("title", dot > 0 ? base.substring(0, dot) : base);
            result.put("content", text.length() > 10000 ? text.substring(0, 10000) : text);
            result.put("truncated", text.length() > 10000);
            result.put("length", text.length());
            return Result.success(result);
        } catch (IllegalArgumentException e) {
            return Result.badRequest(e.getMessage());
        } catch (java.io.IOException e) {
            return Result.error("读取文件失败");
        }
    }

    private String getReferrer(String url) {
        try {
            URL u = new URL(url);
            return u.getProtocol() + "://" + u.getHost() + "/";
        } catch (Exception e) {
            return "https://www.baidu.com/";
        }
    }

    /**
     * 提取标题（多源尝试）
     */
    private String extractTitle(Document doc) {
        // og:title
        Element el = doc.selectFirst("meta[property=og:title]");
        if (el != null && el.hasAttr("content")) return el.attr("content");

        // <title>
        String t = doc.title();
        if (t != null && !t.isEmpty()) return t.split("\\s*[|_]\\s*|\\s+-\\s+")[0].trim();

        // meta name=title
        el = doc.selectFirst("meta[name=title]");
        if (el != null && el.hasAttr("content")) return el.attr("content");

        // h1
        el = doc.selectFirst("h1");
        if (el != null) return el.text();

        return "未知标题";
    }

    /**
     * 智能正文提取（核心算法）
     *
     * 策略顺序：
     * 1. 站点专属选择器
     * 2. 通用选择器
     * 3. 文本密度算法（基于段落密度选最佳容器）
     */
    private String extractContentSmart(Document doc, String url) {
        // 1. 尝试站点专属规则
        String host = getHost(url);
        String[] siteRules = SITE_SELECTORS.get(host);
        if (siteRules != null) {
            for (String selector : siteRules) {
                Element el = doc.selectFirst(selector);
                if (el != null) {
                    String text = extractFromElement(el);
                    if (text != null && text.length() > 50) return text;
                }
            }
        }

        // 2. 通用选择器
        for (String selector : GENERIC_SELECTORS) {
            Element el = doc.selectFirst(selector);
            if (el != null) {
                String text = extractFromElement(el);
                if (text != null && text.length() > 50) return text;
            }
        }

        // 3. 文本密度算法兜底
        return extractByDensity(doc);
    }

    /**
     * 从元素中提取纯文本
     */
    private String extractFromElement(Element container) {
        // 移除噪声标签
        container.select("script, style, nav, header, footer, aside, iframe, noscript, form, button, .ad, .advertisement, .comment, .comments, .related, .share, .social, [class*=ad-], [id*=ad-], [class*=sidebar], [class*=menu], [class*=nav]").remove();

        StringBuilder sb = new StringBuilder();
        collectText(container, sb);
        return sb.toString().trim();
    }

    /**
     * 递归收集文本节点（保留段落结构）
     */
    private void collectText(Element element, StringBuilder sb) {
        for (org.jsoup.nodes.Node node : element.childNodes()) {
            if (node instanceof TextNode) {
                String text = ((TextNode) node).text().trim();
                if (!text.isEmpty()) {
                    sb.append(text);
                }
            } else if (node instanceof Element) {
                String tag = ((Element) node).tagName();
                if (tag.equals("p") || tag.equals("br") || tag.equals("div") || tag.equals("section")) {
                    String childText = ((Element) node).text().trim();
                    if (childText.length() > 8) {
                        if (sb.length() > 0 && !sb.toString().endsWith("\n")) {
                            sb.append("\n");
                        }
                        collectText((Element) node, sb);
                        sb.append("\n");
                    }
                } else if (!tag.equals("script") && !tag.equals("style")) {
                    collectText((Element) node, sb);
                }
            }
        }
    }

    /**
     * 基于文本密度的正文提取算法（类似 Mozilla Readability）
     *
     * 遍历所有块级元素，计算每个元素的"文本密度分数"，选择得分最高的作为正文容器
     */
    private String extractByDensity(Document doc) {
        // 移除明显非正文的区域
        doc.select("script, style, nav, header, footer, aside, iframe, noscript, form").remove();

        double bestScore = 0;
        Element bestEl = null;

        // 检查所有 div/p/article/section
        Pattern PUNCT_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]");
        Pattern EN_WORD_PATTERN = Pattern.compile("[a-zA-Z]{3,}");
        for (Element el : doc.select("div, p, article, section, main")) {
            String text = el.text().trim();
            if (text.length() < 30) continue;

            // 计算密度分：中文按中文字符数，英文按长单词数
            Matcher m = PUNCT_PATTERN.matcher(text);
            int chineseCount = 0;
            while (m.find()) chineseCount++;

            Matcher em = EN_WORD_PATTERN.matcher(text);
            int englishWordCount = 0;
            while (em.find()) englishWordCount++;

            double density;
            if (chineseCount > 5) {
                // 中文为主
                density = (double) chineseCount / text.length();
            } else if (englishWordCount > 3) {
                // 英文为主：用单词密度
                density = (double) englishWordCount / (text.length() / 4.5);
            } else {
                density = 0.01; // 其他语言降权
            }
            double score = density * Math.log(text.length());

            // 惩罚含大量链接的元素（通常是导航/侧栏）
            int linkCount = el.select("a").size();
            int linkTextLen = 0;
            for (Element a : el.select("a")) linkTextLen += a.text().length();
            if (text.length() > 0 && linkTextLen > text.length() * 0.6) score *= 0.1;

            // 加分：包含多个<p>子元素
            int pCount = el.select("p").size();
            score *= (1 + pCount * 0.2);

            if (score > bestScore) {
                bestScore = score;
                bestEl = el;
            }
        }

        if (bestEl != null) {
            return extractFromElement(bestEl);
        }

        // 最终兜底
        return Jsoup.clean(doc.body().html(), Safelist.none()).trim();
    }

    /**
     * 清理提取的内容
     */
    private String cleanContent(String content) {
        // 合并多余空白
        content = content.replaceAll("[\\s&&[^\\n]]+", " ");
        // 去除超短行和无效行
        String[] lines = content.split("\n");
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            line = line.trim();
            if (line.length() < 6) continue;
            if (line.matches("^\\d+$")) continue;
            if (line.matches("^[\\s\\p{Punct}]{1,5}$")) continue;
            // 去除常见垃圾行
            if (line.contains("点击进入") || line.contains("扫码关注") || line.contains("责任编辑")
                || line.contains("返回顶部") || line.contains("登录注册") || line.contains("APP下载")) continue;
            sb.append(line).append("\n");
        }
        String result = sb.toString().trim();
        // 截断过长内容
        if (result.length() > 50000) result = result.substring(0, 50000);
        return result;
    }

    /**
     * 从URL提取主机名（用于匹配站点规则）
     */
    private String getHost(String url) {
        try {
            String host = new URL(url).getHost();
            // 匹配站点规则的key
            for (String key : SITE_SELECTORS.keySet()) {
                if (host.contains(key)) return key;
            }
        } catch (Exception ignored) {}
        return "";
    }
}
