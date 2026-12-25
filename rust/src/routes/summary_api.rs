use super::helpers::{ok, ok_empty_msg, ok_msg, Page, JsonResult, row_f64, row_i64, row_opt_i64, row_str};
use crate::auth::AuthUser;
use crate::config::{clamp_page, like_contains, now_str};
use crate::error::AppError;
use crate::state::AppState;
use crate::textrank;
use axum::extract::{Path, Query, State};
use axum::Json;
use serde::Deserialize;
use serde_json::{json, Map, Value};
use std::time::{Duration, Instant};

#[derive(Deserialize)]
pub struct SummaryReq {
    pub title: Option<String>,
    pub text: Option<String>,
    #[serde(rename = "sentenceCount", alias = "sentence_count", default = "default_sc")]
    pub sentence_count: i32,
    #[serde(rename = "similarityThreshold", alias = "similarity_threshold", default = "default_th")]
    pub similarity_threshold: f64,
    #[serde(rename = "dampingFactor", alias = "damping_factor", default = "default_d")]
    pub damping_factor: f64,
    #[serde(rename = "titleWeight", alias = "title_weight", default = "default_tw")]
    pub title_weight: f64,
    #[serde(rename = "firstParaWeight", alias = "first_para_weight", default = "default_fp")]
    pub first_para_weight: f64,
    #[serde(rename = "lastParaWeight", alias = "last_para_weight", default = "default_lp")]
    pub last_para_weight: f64,
    pub category: Option<String>,
}
fn default_sc() -> i32 { 3 }
fn default_th() -> f64 { 0.10 }
fn default_d() -> f64 { 0.85 }
fn default_tw() -> f64 { 1.5 }
fn default_fp() -> f64 { 1.3 }
fn default_lp() -> f64 { 1.1 }

pub async fn generate(State(st): State<AppState>, user: AuthUser, Json(req): Json<SummaryReq>) -> JsonResult<Value> {
    let text = req.text.clone().unwrap_or_default();
    if text.trim().is_empty() {
        return Err(AppError::bad("新闻正文不能为空"));
    }
    let chars = text.chars().count();
    if !(50..=10_000).contains(&chars) {
        return Err(AppError::bad("新闻正文需在50到10000字之间"));
    }
    let title_raw = req.title.clone().unwrap_or_default();
    if title_raw.chars().count() > 300 {
        return Err(AppError::bad("标题不能超过300字"));
    }
    if !(1..=10).contains(&req.sentence_count) {
        return Err(AppError::bad(if req.sentence_count < 1 { "提取句数至少为1" } else { "提取句数最多为10" }));
    }
    let start = Instant::now();
    let params = json!({
        "text": text,
        "sentence_count": req.sentence_count,
        "similarity_threshold": req.similarity_threshold,
        "damping_factor": req.damping_factor,
        "title_weight": req.title_weight,
        "first_para_weight": req.first_para_weight,
        "last_para_weight": req.last_para_weight,
    });
    let result = textrank::process(&st.cfg.python, &st.cfg.script, Duration::from_secs(st.cfg.timeout_secs), &params).await?;
    let process_time = start.elapsed().as_millis() as i64;
    let summary_text = result.get("summary_text").and_then(|v| v.as_str()).unwrap_or("").to_string();
    if summary_text.trim().is_empty() {
        return Err(AppError::algo("算法未能提取出摘要句"));
    }
    let original_length = text.chars().count() as i64;
    let summary_length = summary_text.chars().count() as i64;
    let ratio = ((summary_length as f64 / original_length as f64) * 10000.0).round() / 100.0;
    let mut algo_params = params.as_object().cloned().unwrap_or_default();
    algo_params.remove("text");
    let algo_params_s = serde_json::to_string(&algo_params).unwrap_or_else(|_| "{}".into());
    let keywords_s = keyword_string(result.get("keywords"));
    let title = {
        let t = title_raw.trim();
        if t.is_empty() { auto_title(&text) } else { t.to_string() }
    };
    let category = req.category.clone().filter(|s| !s.is_empty()).unwrap_or_else(|| "时政".into());
    let result_json = serde_json::to_string(&Value::Object(result.clone())).unwrap_or_else(|_| "{}".into());
    let now = now_str();
    let id = st.last_id_after(
        sqlx::query(
            "INSERT INTO t_summary_record (user_id, title, original_text, original_length, summary_text, summary_length, sentence_count, algorithm_params, keywords, process_time, compression_ratio, category, result_json, create_time) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
        )
        .bind(user.id)
        .bind(&title)
        .bind(&text)
        .bind(original_length)
        .bind(&summary_text)
        .bind(summary_length)
        .bind(req.sentence_count as i64)
        .bind(&algo_params_s)
        .bind(&keywords_s)
        .bind(process_time)
        .bind(ratio)
        .bind(&category)
        .bind(&result_json)
        .bind(&now),
    ).await?;
    let rec = Rec {
        id,
        title,
        category: Some(category),
        original_text: text,
        summary_text,
        score: None,
        create_time: Some(now),
        process_time: Some(process_time),
        algorithm_params: Some(algo_params_s),
        original_length: Some(original_length),
        summary_length: Some(summary_length),
        compression_ratio: Some(ratio),
        sentence_count: Some(req.sentence_count as i64),
    };
    ok_msg("摘要生成成功", to_detail(&rec, Some(&result)))
}

struct Rec {
    id: i64,
    title: String,
    category: Option<String>,
    original_text: String,
    summary_text: String,
    score: Option<i64>,
    create_time: Option<String>,
    process_time: Option<i64>,
    algorithm_params: Option<String>,
    original_length: Option<i64>,
    summary_length: Option<i64>,
    compression_ratio: Option<f64>,
    sentence_count: Option<i64>,
}

fn to_detail(r: &Rec, result: Option<&Map<String, Value>>) -> Value {
    let algo = r.algorithm_params.as_ref().and_then(|s| serde_json::from_str::<Value>(s).ok());
    json!({
        "recordId": r.id,
        "title": r.title,
        "category": r.category,
        "originalText": r.original_text,
        "summaryText": r.summary_text,
        "score": r.score,
        "createTime": r.create_time,
        "processTime": r.process_time,
        "algorithmParams": algo,
        "stats": {
            "originalLength": r.original_length,
            "summaryLength": r.summary_length,
            "compressionRatio": r.compression_ratio,
            "extractedCount": r.sentence_count,
            "totalSentences": result.and_then(|m| m.get("total_sentences")).cloned(),
            "iterations": result.and_then(|m| m.get("iterations")).cloned(),
        },
        "hasVisualization": result.is_some(),
        "ranked": result.and_then(|m| m.get("ranked")).cloned(),
        "sentences": result.and_then(|m| m.get("sentences")).cloned(),
        "all_sentences": result.and_then(|m| m.get("all_sentences")).cloned(),
        "keywords": result.and_then(|m| m.get("keywords")).cloned(),
        "similarityMatrix": result.and_then(|m| m.get("similarity_matrix")).cloned(),
    })
}

fn keyword_string(keywords: Option<&Value>) -> String {
    let Some(Value::Array(arr)) = keywords else { return String::new() };
    arr.iter()
        .filter_map(|o| {
            let s = if let Some(m) = o.as_object() {
                m.get("word").and_then(|w| w.as_str()).map(|s| s.to_string())
            } else {
                o.as_str().map(|s| s.to_string())
            };
            s.filter(|s| !s.is_empty() && s != "null")
        })
        .take(20)
        .collect::<Vec<_>>()
        .join(",")
}

fn auto_title(text: &str) -> String {
    let t = text.trim();
    let first = t.chars().take_while(|c| !"。！？!?\n".contains(*c)).collect::<String>().trim().to_string();
    if first.chars().count() > 30 {
        format!("{}…", first.chars().take(30).collect::<String>())
    } else {
        first
    }
}

async fn get_owned(st: &AppState, id: i64, user_id: i64) -> Result<(Rec, Option<String>), AppError> {
    let row = sqlx::query(
        "SELECT id, title, category, original_text, summary_text, score, create_time, process_time, algorithm_params, original_length, summary_length, compression_ratio, sentence_count, result_json FROM t_summary_record WHERE id = ? AND user_id = ?",
    )
    .bind(id)
    .bind(user_id)
    .fetch_optional(&st.pool)
    .await?
    .ok_or_else(|| AppError::not_found("记录不存在"))?;
    let rec = Rec {
        id: row_i64(&row, 0),
        title: row_str(&row, 1).unwrap_or_default(),
        category: row_str(&row, 2),
        original_text: row_str(&row, 3).unwrap_or_default(),
        summary_text: row_str(&row, 4).unwrap_or_default(),
        score: row_opt_i64(&row, 5),
        create_time: row_str(&row, 6),
        process_time: row_opt_i64(&row, 7),
        algorithm_params: row_str(&row, 8),
        original_length: row_opt_i64(&row, 9),
        summary_length: row_opt_i64(&row, 10),
        compression_ratio: row_f64(&row, 11),
        sentence_count: row_opt_i64(&row, 12),
    };
    Ok((rec, row_str(&row, 13)))
}

pub async fn detail(State(st): State<AppState>, user: AuthUser, Path(id): Path<i64>) -> JsonResult<Value> {
    let (rec, result_json) = get_owned(&st, id, user.id).await?;
    let result = result_json.as_ref().and_then(|s| serde_json::from_str::<Value>(s).ok()).and_then(|v| v.as_object().cloned());
    ok(to_detail(&rec, result.as_ref()))
}

pub async fn delete_one(State(st): State<AppState>, user: AuthUser, Path(id): Path<i64>) -> JsonResult<()> {
    let _ = get_owned(&st, id, user.id).await?;
    sqlx::query("DELETE FROM t_summary_record WHERE id = ? AND user_id = ?")
        .bind(id)
        .bind(user.id)
        .execute(&st.pool)
        .await?;
    ok_empty_msg("删除成功")
}

#[derive(Deserialize)]
pub struct ScoreQ {
    pub id: i64,
    pub score: Option<i32>,
}

pub async fn rate(State(st): State<AppState>, user: AuthUser, Query(q): Query<ScoreQ>) -> JsonResult<()> {
    let score = q.score.unwrap_or(0);
    if !(1..=5).contains(&score) {
        return Err(AppError::bad("评分必须在1-5之间"));
    }
    let _ = get_owned(&st, q.id, user.id).await?;
    sqlx::query("UPDATE t_summary_record SET score = ? WHERE id = ?")
        .bind(score as i64)
        .bind(q.id)
        .execute(&st.pool)
        .await?;
    ok_empty_msg("评分成功")
}

pub async fn export_txt(State(st): State<AppState>, user: AuthUser, Path(id): Path<i64>) -> JsonResult<String> {
    let (r, _) = get_owned(&st, id, user.id).await?;
    let line = "=".repeat(50);
    let mut sb = format!("{line}\n新闻摘要导出\n{line}\n");
    if !r.title.is_empty() {
        sb.push_str(&format!("标题：{}\n", r.title));
    }
    sb.push_str(&format!("生成时间：{}\n", r.create_time.unwrap_or_default()));
    sb.push_str(&format!("{}\n", "-".repeat(50)));
    sb.push_str(&format!("【原文】\n{}\n\n", r.original_text));
    sb.push_str(&format!("【摘要】\n{}\n", r.summary_text));
    // keywords from rec? we didn't load keywords string. Fine if omitted unless we have it.
    ok(sb)
}

pub async fn export_json(State(st): State<AppState>, user: AuthUser, Path(id): Path<i64>) -> JsonResult<String> {
    let (rec, result_json) = get_owned(&st, id, user.id).await?;
    let result = result_json.as_ref().and_then(|s| serde_json::from_str::<Value>(s).ok()).and_then(|v| v.as_object().cloned());
    let pretty = serde_json::to_string_pretty(&to_detail(&rec, result.as_ref())).unwrap_or_else(|_| "{}".into());
    ok(pretty)
}

#[derive(Deserialize)]
pub struct PageQ {
    #[serde(rename = "pageNum", default = "one")]
    page_num: i64,
    #[serde(rename = "pageSize", default = "ten")]
    page_size: i64,
    category: Option<String>,
    keyword: Option<String>,
}
fn one() -> i64 { 1 }
fn ten() -> i64 { 10 }

pub async fn history_page(State(st): State<AppState>, user: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    page_of(&st, user.id, q.page_num, q.page_size, q.category.as_deref(), q.keyword.as_deref()).await
}

pub async fn history(State(st): State<AppState>, user: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    page_of(&st, user.id, q.page_num, q.page_size, None, q.keyword.as_deref()).await
}

async fn page_of(st: &AppState, user_id: i64, page_num: i64, page_size: i64, category: Option<&str>, keyword: Option<&str>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(page_num, page_size);
    let mut where_sql = String::from("WHERE user_id = ?");
    if category.map(|s| !s.is_empty()).unwrap_or(false) {
        where_sql.push_str(" AND category = ?");
    }
    let kw = keyword.map(str::trim).filter(|s| !s.is_empty()).map(like_contains);
    if kw.is_some() {
        where_sql.push_str(" AND (title LIKE ? OR original_text LIKE ? OR summary_text LIKE ?)");
    }
    let count_sql = format!("SELECT COUNT(*) FROM t_summary_record {where_sql}");
    let mut cq = sqlx::query(&count_sql).bind(user_id);
    if let Some(c) = category.filter(|s| !s.is_empty()) {
        cq = cq.bind(c);
    }
    if let Some(k) = kw.as_ref() {
        cq = cq.bind(k).bind(k).bind(k);
    }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let list_sql = format!(
        "SELECT id, user_id, title, original_text, original_length, summary_text, summary_length, sentence_count, algorithm_params, keywords, process_time, compression_ratio, category, score, create_time FROM t_summary_record {where_sql} ORDER BY create_time DESC, id DESC LIMIT ? OFFSET ?"
    );
    let mut lq = sqlx::query(&list_sql).bind(user_id);
    if let Some(c) = category.filter(|s| !s.is_empty()) {
        lq = lq.bind(c);
    }
    if let Some(k) = kw.as_ref() {
        lq = lq.bind(k).bind(k).bind(k);
    }
    lq = lq.bind(size).bind(offset);
    let rows = lq.fetch_all(&st.pool).await?;
    let records = rows.iter().map(|row| super::helpers::row_to_json(row, &["result_json", "password"])).map(Value::Object).collect();
    ok(Page::new(records, total, current, size))
}

pub async fn stats(State(st): State<AppState>, _user: AuthUser) -> JsonResult<Value> {
    // 欢迎页在登录后访问；接口本身需要登录（不在白名单）
    let total = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_summary_record").fetch_one(&st.pool).await?, 0);
    let words = row_opt_i64(&sqlx::query("SELECT COALESCE(SUM(original_length),0) FROM t_summary_record").fetch_one(&st.pool).await?, 0).unwrap_or(0);
    let min_row = sqlx::query("SELECT MIN(create_time) FROM t_summary_record").fetch_one(&st.pool).await?;
    let min_t = row_str(&min_row, 0);
    let running_days = running_days(min_t.as_deref());
    let avg_row = sqlx::query("SELECT AVG(compression_ratio) FROM t_summary_record").fetch_one(&st.pool).await?;
    let avg = row_f64(&avg_row, 0).unwrap_or(0.0);
    let (y0, y1) = yesterday_bounds();
    let y = row_i64(
        &sqlx::query("SELECT COUNT(*) FROM t_summary_record WHERE create_time >= ? AND create_time < ?")
            .bind(&y0)
            .bind(&y1)
            .fetch_one(&st.pool)
            .await?,
        0,
    );
    let users = row_i64(
        &sqlx::query("SELECT COUNT(*) FROM t_user WHERE COALESCE(deleted,0)=0").fetch_one(&st.pool).await?,
        0,
    );
    ok(json!({
        "totalCount": total,
        "totalWords": words,
        "runningDays": if running_days == 0 { 1 } else { running_days },
        "avgRatio": format!("{avg:.2}"),
        "yesterdayCount": y,
        "userCount": users,
    }))
}

fn running_days(min_t: Option<&str>) -> i64 {
    let Some(s) = min_t else { return 1 };
    let s = s.replace('T', " ");
    let start = chrono::NaiveDateTime::parse_from_str(&s, "%Y-%m-%d %H:%M:%S")
        .ok()
        .or_else(|| chrono::NaiveDate::parse_from_str(&s[..s.len().min(10)], "%Y-%m-%d").ok().map(|d| d.and_hms_opt(0,0,0).unwrap()));
    let Some(start) = start else { return 1 };
    let now = chrono::Local::now().naive_local();
    (now.date() - start.date()).num_days().max(0) + 1
}

fn yesterday_bounds() -> (String, String) {
    let today = chrono::Local::now().date_naive();
    let y = today - chrono::Duration::days(1);
    (format!("{y} 00:00:00"), format!("{today} 00:00:00"))
}
