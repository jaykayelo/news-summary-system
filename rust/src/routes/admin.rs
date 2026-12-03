use super::helpers::{
    ok, ok_empty_msg, ok_msg, row_i64, row_str, row_to_json, validate_register, Page, JsonResult,
};
use crate::auth::{hash_password, AuthUser};
use crate::config::{clamp_page, like_contains, now_str};
use crate::error::AppError;
use crate::state::AppState;
use axum::extract::{Path, Query, State};
use axum::Json;
use serde::Deserialize;
use serde_json::{json, Value};

// ---------- announcements ----------
pub async fn public_announcements(State(st): State<AppState>) -> JsonResult<Vec<Value>> {
    let rows = sqlx::query("SELECT id, title, content, publisher_id, publisher_name, status, create_time FROM t_announcement WHERE status = 1 ORDER BY create_time DESC")
        .fetch_all(&st.pool).await?;
    Ok(Json(crate::error::ApiBody::ok(rows.iter().map(|r| Value::Object(row_to_json(r, &[]))).collect())))
}

pub async fn announcements_all(State(st): State<AppState>, _admin: AuthUser) -> JsonResult<Vec<Value>> {
    let rows = sqlx::query("SELECT id, title, content, publisher_id, publisher_name, status, create_time FROM t_announcement ORDER BY create_time DESC")
        .fetch_all(&st.pool).await?;
    Ok(Json(crate::error::ApiBody::ok(rows.iter().map(|r| Value::Object(row_to_json(r, &[]))).collect())))
}

pub async fn announcement_save(State(st): State<AppState>, admin: AuthUser, Json(body): Json<Value>) -> JsonResult<()> {
    let title = body.get("title").and_then(|v| v.as_str()).unwrap_or("").trim().to_string();
    if title.is_empty() {
        return Err(AppError::bad("公告标题不能为空"));
    }
    let content = body.get("content").and_then(|v| v.as_str()).unwrap_or("").to_string();
    let status = body.get("status").and_then(|v| v.as_i64()).unwrap_or(0);
    let now = now_str();
    if let Some(id) = body.get("id").and_then(|v| v.as_i64()) {
        sqlx::query("UPDATE t_announcement SET title=?, content=?, publisher_id=?, publisher_name=?, status=? WHERE id=?")
            .bind(&title).bind(&content).bind(admin.id).bind(&admin.username).bind(status).bind(id)
            .execute(&st.pool).await?;
    } else {
        sqlx::query("INSERT INTO t_announcement (title, content, publisher_id, publisher_name, status, create_time) VALUES (?,?,?,?,?,?)")
            .bind(&title).bind(&content).bind(admin.id).bind(&admin.username).bind(status).bind(&now)
            .execute(&st.pool).await?;
    }
    ok_empty_msg("保存成功")
}

pub async fn announcement_delete(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>) -> JsonResult<()> {
    let r = sqlx::query("DELETE FROM t_announcement WHERE id=?").bind(id).execute(&st.pool).await?;
    if r.rows_affected() > 0 { ok_empty_msg("删除成功") } else { Err(AppError::biz("删除失败")) }
}

#[derive(Deserialize)]
pub struct StatusQ { pub status: Option<i32> }

pub async fn announcement_status(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>, Query(q): Query<StatusQ>) -> JsonResult<()> {
    let status = q.status.unwrap_or(-1);
    if !(0..=2).contains(&status) {
        return Err(AppError::bad("状态只能是 0/1/2"));
    }
    let r = sqlx::query("UPDATE t_announcement SET status=? WHERE id=?").bind(status as i64).bind(id).execute(&st.pool).await?;
    if r.rows_affected() > 0 { ok_empty_msg("操作成功") } else { Err(AppError::biz("操作失败")) }
}

// ---------- admin apply ----------
#[derive(Deserialize, Default)]
pub struct ApplyReq {
    pub username: Option<String>,
    pub password: Option<String>,
    #[serde(rename = "realName")]
    pub real_name: Option<String>,
    pub email: Option<String>,
    pub reason: Option<String>,
}

pub async fn apply(State(st): State<AppState>, Json(req): Json<ApplyReq>) -> JsonResult<i64> {
    let username = req.username.clone().unwrap_or_default();
    let password = req.password.clone().unwrap_or_default();
    validate_register(&username, &password, req.email.as_deref(), req.reason.as_deref(), true)?;
    if sqlx::query("SELECT id FROM t_user WHERE username=?").bind(&username).fetch_optional(&st.pool).await?.is_some() {
        return Err(AppError::biz("该用户名已被注册"));
    }
    let exist = sqlx::query("SELECT id, status FROM t_admin_apply WHERE username=?")
        .bind(&username).fetch_optional(&st.pool).await?;
    if let Some(row) = &exist {
        if row_i64(row, 1) == 0 {
            return Err(AppError::biz("您已提交过管理员申请，请等待审核"));
        }
    }
    let hash = hash_password(&password)?;
    let real = req.real_name.as_deref().filter(|s| !s.is_empty()).unwrap_or(&username);
    let email = req.email.clone().unwrap_or_default();
    let reason = req.reason.clone().unwrap_or_default().trim().to_string();
    let now = now_str();
    let id = if let Some(row) = exist {
        let id = row_i64(&row, 0);
        sqlx::query("UPDATE t_admin_apply SET password=?, real_name=?, email=?, reason=?, status=0, reviewer_id=NULL, review_note=NULL, review_time=NULL, apply_time=? WHERE id=?")
            .bind(&hash).bind(real).bind(&email).bind(&reason).bind(&now).bind(id)
            .execute(&st.pool).await?;
        id
    } else {
        st.last_id_after(
            sqlx::query("INSERT INTO t_admin_apply (username, password, real_name, email, reason, status, apply_time) VALUES (?,?,?,?,?,0,?)")
                .bind(&username).bind(&hash).bind(real).bind(&email).bind(&reason).bind(&now),
        ).await?
    };
    Ok(Json(crate::error::ApiBody::ok_msg("管理员申请已提交，请等待审核", id)))
}

#[derive(Deserialize)]
pub struct ReviewQ {
    pub status: Option<i32>,
    #[serde(rename = "reviewNote")]
    pub review_note: Option<String>,
}

pub async fn review(State(st): State<AppState>, admin: AuthUser, Path(id): Path<i64>, Query(q): Query<ReviewQ>) -> JsonResult<()> {
    let status = q.status.unwrap_or(-1);
    if status != 1 && status != 2 {
        return Err(AppError::bad("审核状态只能是 1（通过）或 2（拒绝）"));
    }
    let row = sqlx::query("SELECT id, username, password, real_name, email, status FROM t_admin_apply WHERE id=?")
        .bind(id).fetch_optional(&st.pool).await?
        .ok_or_else(|| AppError::biz("申请记录不存在"))?;
    if row_i64(&row, 5) != 0 {
        return Err(AppError::biz("该申请已审核，请勿重复操作"));
    }
    let username = row_str(&row, 1).unwrap_or_default();
    if status == 1 && sqlx::query("SELECT id FROM t_user WHERE username=?").bind(&username).fetch_optional(&st.pool).await?.is_some() {
        return Err(AppError::biz("该用户名已被注册，无法通过"));
    }
    let now = now_str();
    sqlx::query("UPDATE t_admin_apply SET status=?, reviewer_id=?, review_note=?, review_time=? WHERE id=?")
        .bind(status as i64).bind(admin.id).bind(q.review_note.clone()).bind(&now).bind(id)
        .execute(&st.pool).await?;
    if status == 1 {
        let password = row_str(&row, 2).unwrap_or_default();
        let real = row_str(&row, 3);
        let email = row_str(&row, 4);
        sqlx::query("INSERT INTO t_user (username, password, real_name, email, role, status, create_time, deleted) VALUES (?,?,?,?,1,0,?,0)")
            .bind(&username).bind(&password).bind(real).bind(email).bind(&now)
            .execute(&st.pool).await?;
    }
    let msg = if status == 1 { "审核通过，已自动创建管理员账号" } else { "已拒绝该申请" };
    ok_empty_msg(msg)
}

#[derive(Deserialize)]
pub struct PageQ {
    #[serde(rename = "pageNum", default = "one")]
    page_num: i64,
    #[serde(rename = "pageSize", default = "ten")]
    page_size: i64,
    keyword: Option<String>,
    status: Option<i32>,
    action: Option<String>,
    #[serde(rename = "startDate")]
    start_date: Option<String>,
    #[serde(rename = "endDate")]
    end_date: Option<String>,
}
fn one() -> i64 { 1 }
fn ten() -> i64 { 10 }

pub async fn apply_page(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(q.page_num, q.page_size);
    let mut wh = String::from("WHERE 1=1");
    let kw = q.keyword.as_deref().filter(|s| !s.is_empty()).map(like_contains);
    if kw.is_some() {
        wh.push_str(" AND (username LIKE ? OR email LIKE ? OR real_name LIKE ?)");
    }
    if q.status.is_some() {
        wh.push_str(" AND status = ?");
    }
    let csql = format!("SELECT COUNT(*) FROM t_admin_apply {wh}");
    let mut cq = sqlx::query(&csql);
    if let Some(k) = kw.as_ref() { cq = cq.bind(k).bind(k).bind(k); }
    if let Some(s) = q.status { cq = cq.bind(s as i64); }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let lsql = format!(
        "SELECT id, username, real_name, email, reason, status, reviewer_id, review_note, apply_time, review_time FROM t_admin_apply {wh} ORDER BY apply_time DESC LIMIT ? OFFSET ?");
    let mut lq = sqlx::query(&lsql);
    if let Some(k) = kw.as_ref() { lq = lq.bind(k).bind(k).bind(k); }
    if let Some(s) = q.status { lq = lq.bind(s as i64); }
    let rows = lq.bind(size).bind(offset).fetch_all(&st.pool).await?;
    let records = rows.iter().map(|r| Value::Object(row_to_json(r, &["password"]))).collect();
    ok(Page::new(records, total, current, size))
}

pub async fn apply_detail(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>) -> JsonResult<Value> {
    let row = sqlx::query("SELECT id, username, real_name, email, reason, status, reviewer_id, review_note, apply_time, review_time FROM t_admin_apply WHERE id=?")
        .bind(id).fetch_optional(&st.pool).await?
        .ok_or_else(|| AppError::not_found("记录不存在"))?;
    ok(Value::Object(row_to_json(&row, &["password"])))
}

pub async fn apply_delete(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>) -> JsonResult<()> {
    sqlx::query("DELETE FROM t_admin_apply WHERE id=?").bind(id).execute(&st.pool).await?;
    ok_empty_msg("删除成功")
}

// ---------- users ----------
pub async fn users_page(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(q.page_num, q.page_size);
    let mut wh = String::from("WHERE COALESCE(deleted,0)=0");
    let kw = q.keyword.as_deref().filter(|s| !s.is_empty()).map(like_contains);
    if kw.is_some() {
        wh.push_str(" AND (username LIKE ? OR real_name LIKE ?)");
    }
    let csql = format!("SELECT COUNT(*) FROM t_user {wh}");
    let mut cq = sqlx::query(&csql);
    if let Some(k) = kw.as_ref() { cq = cq.bind(k).bind(k); }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let lsql = format!(
        "SELECT id, username, real_name, email, nickname, avatar_url, phone, role, status, create_time, deleted FROM t_user {wh} ORDER BY create_time DESC LIMIT ? OFFSET ?");
    let mut lq = sqlx::query(&lsql);
    if let Some(k) = kw.as_ref() { lq = lq.bind(k).bind(k); }
    let rows = lq.bind(size).bind(offset).fetch_all(&st.pool).await?;
    let records = rows.iter().map(|r| Value::Object(row_to_json(r, &["password"]))).collect();
    ok(Page::new(records, total, current, size))
}

pub async fn user_status(State(st): State<AppState>, admin: AuthUser, Path(id): Path<i64>, Query(q): Query<StatusQ>) -> JsonResult<()> {
    let status = q.status.unwrap_or(-1);
    if status != 0 && status != 1 {
        return Err(AppError::bad("状态只能是 0 或 1"));
    }
    if id == admin.id {
        return Err(AppError::bad("不能禁用自己的账号"));
    }
    let r = sqlx::query("UPDATE t_user SET status=? WHERE id=?").bind(status as i64).bind(id).execute(&st.pool).await?;
    if r.rows_affected() > 0 { Ok(Json(crate::error::ok_empty())) } else { Err(AppError::biz("操作失败")) }
}

pub async fn user_delete(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>) -> JsonResult<()> {
    // 逻辑删除
    let r = sqlx::query("UPDATE t_user SET deleted=1 WHERE id=?").bind(id).execute(&st.pool).await?;
    if r.rows_affected() > 0 { ok_empty_msg("删除成功") } else { Err(AppError::biz("删除失败")) }
}

// ---------- records ----------
pub async fn records_page(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(q.page_num, q.page_size);
    let mut wh = String::from("WHERE 1=1");
    let kw = q.keyword.as_deref().filter(|s| !s.is_empty()).map(like_contains);
    if kw.is_some() {
        wh.push_str(" AND (title LIKE ? OR original_text LIKE ?)");
    }
    let csql = format!("SELECT COUNT(*) FROM t_summary_record {wh}");
    let mut cq = sqlx::query(&csql);
    if let Some(k) = kw.as_ref() { cq = cq.bind(k).bind(k); }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let lsql = format!(
        "SELECT id, user_id, title, original_text, original_length, summary_text, summary_length, sentence_count, algorithm_params, keywords, process_time, compression_ratio, category, score, create_time FROM t_summary_record {wh} ORDER BY create_time DESC LIMIT ? OFFSET ?");
    let mut lq = sqlx::query(&lsql);
    if let Some(k) = kw.as_ref() { lq = lq.bind(k).bind(k); }
    let rows = lq.bind(size).bind(offset).fetch_all(&st.pool).await?;
    let records = rows.iter().map(|r| Value::Object(row_to_json(r, &["result_json"]))).collect();
    ok(Page::new(records, total, current, size))
}

pub async fn records_stats(State(st): State<AppState>, _admin: AuthUser) -> JsonResult<Value> {
    let total = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_summary_record").fetch_one(&st.pool).await?, 0);
    ok(json!({ "totalRecords": total }))
}

// ---------- stopwords ----------
pub async fn stopwords_page(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(q.page_num, q.page_size);
    let mut wh = String::from("WHERE 1=1");
    let kw = q.keyword.as_deref().filter(|s| !s.is_empty()).map(like_contains);
    if kw.is_some() { wh.push_str(" AND word LIKE ?"); }
    let csql = format!("SELECT COUNT(*) FROM t_stopword {wh}");
    let mut cq = sqlx::query(&csql);
    if let Some(k) = kw.as_ref() { cq = cq.bind(k); }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let lsql = format!("SELECT id, word, pos, source, status, create_time FROM t_stopword {wh} ORDER BY id ASC LIMIT ? OFFSET ?");
    let mut lq = sqlx::query(&lsql);
    if let Some(k) = kw.as_ref() { lq = lq.bind(k); }
    let rows = lq.bind(size).bind(offset).fetch_all(&st.pool).await?;
    ok(Page::new(rows.iter().map(|r| Value::Object(row_to_json(r, &[]))).collect(), total, current, size))
}

#[derive(Deserialize)]
pub struct KwQ { pub keyword: Option<String> }

pub async fn stopwords_search(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<KwQ>) -> JsonResult<Vec<Value>> {
    let k = like_contains(q.keyword.as_deref().unwrap_or(""));
    let rows = sqlx::query("SELECT id, word, pos, source, status, create_time FROM t_stopword WHERE word LIKE ? ORDER BY id ASC LIMIT 50")
        .bind(&k).fetch_all(&st.pool).await?;
    ok(rows.iter().map(|r| Value::Object(row_to_json(r, &[]))).collect())
}

pub async fn stopword_add(State(st): State<AppState>, _admin: AuthUser, Json(body): Json<Value>) -> JsonResult<()> {
    let word = body.get("word").and_then(|v| v.as_str()).unwrap_or("").trim().to_string();
    if word.is_empty() { return Err(AppError::biz("停用词不能为空")); }
    let n = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_stopword WHERE word=?").bind(&word).fetch_one(&st.pool).await?, 0);
    if n > 0 { return Err(AppError::biz(format!("停用词已存在: {word}"))); }
    let now = now_str();
    sqlx::query("INSERT INTO t_stopword (word, status, source, create_time) VALUES (?,0,1,?)").bind(&word).bind(&now).execute(&st.pool).await?;
    ok_empty_msg("添加成功")
}

pub async fn stopwords_batch(State(st): State<AppState>, _admin: AuthUser, Json(words): Json<Vec<String>>) -> JsonResult<i64> {
    let mut count = 0i64;
    let now = now_str();
    for w in words {
        let w = w.trim();
        if w.is_empty() { continue; }
        let r = sqlx::query("INSERT INTO t_stopword (word, status, source, create_time) VALUES (?,0,1,?)").bind(w).bind(&now).execute(&st.pool).await;
        if r.is_ok() { count += 1; }
    }
    ok_msg(format!("成功导入{count}条"), count)
}

pub async fn stopword_delete(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>) -> JsonResult<()> {
    let r = sqlx::query("DELETE FROM t_stopword WHERE id=?").bind(id).execute(&st.pool).await?;
    if r.rows_affected() > 0 { ok_empty_msg("删除成功") } else { Err(AppError::biz("删除失败")) }
}

// ---------- banned words ----------
pub async fn banned_batch(State(st): State<AppState>, _admin: AuthUser, Json(words): Json<Vec<String>>) -> JsonResult<i64> {
    let before = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_banned_word").fetch_one(&st.pool).await?, 0);
    let now = now_str();
    for w in words {
        let w = w.trim();
        if w.is_empty() { continue; }
        let n = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_banned_word WHERE word=?").bind(w).fetch_one(&st.pool).await?, 0);
        if n == 0 {
            let _ = sqlx::query("INSERT INTO t_banned_word (word, create_time) VALUES (?,?)").bind(w).bind(&now).execute(&st.pool).await;
        }
    }
    let after = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_banned_word").fetch_one(&st.pool).await?, 0);
    ok(after - before)
}

#[derive(Deserialize)]
pub struct TextBody { pub text: Option<String> }

pub async fn banned_check(State(st): State<AppState>, _user: AuthUser, Json(body): Json<TextBody>) -> JsonResult<Vec<String>> {
    let text = body.text.unwrap_or_default();
    if text.trim().is_empty() {
        return Err(AppError::biz("待检查的文本不能为空"));
    }
    let rows = sqlx::query("SELECT word FROM t_banned_word").fetch_all(&st.pool).await?;
    let mut found = Vec::new();
    for r in rows {
        if let Some(w) = row_str(&r, 0) {
            if !w.trim().is_empty() && text.contains(&w) {
                found.push(w);
            }
        }
    }
    ok(found)
}

pub async fn banned_page(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(q.page_num, q.page_size);
    let mut wh = String::from("WHERE 1=1");
    let kw = q.keyword.as_deref().filter(|s| !s.is_empty()).map(|s| like_contains(s.trim()));
    if kw.is_some() { wh.push_str(" AND word LIKE ?"); }
    let csql = format!("SELECT COUNT(*) FROM t_banned_word {wh}");
    let mut cq = sqlx::query(&csql);
    if let Some(k) = kw.as_ref() { cq = cq.bind(k); }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let lsql = format!("SELECT id, word, create_time FROM t_banned_word {wh} ORDER BY create_time DESC LIMIT ? OFFSET ?");
    let mut lq = sqlx::query(&lsql);
    if let Some(k) = kw.as_ref() { lq = lq.bind(k); }
    let rows = lq.bind(size).bind(offset).fetch_all(&st.pool).await?;
    ok(Page::new(rows.iter().map(|r| Value::Object(row_to_json(r, &[]))).collect(), total, current, size))
}

pub async fn banned_add(State(st): State<AppState>, _admin: AuthUser, Json(body): Json<Value>) -> JsonResult<()> {
    let word = body.get("word").and_then(|v| v.as_str()).unwrap_or("").trim().to_string();
    if word.is_empty() { return Err(AppError::biz("违禁词内容不能为空")); }
    let n = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_banned_word WHERE word=?").bind(&word).fetch_one(&st.pool).await?, 0);
    if n > 0 { return Err(AppError::biz("该违禁词已存在")); }
    let now = now_str();
    sqlx::query("INSERT INTO t_banned_word (word, create_time) VALUES (?,?)").bind(&word).bind(&now).execute(&st.pool).await?;
    ok_empty_msg("添加成功")
}

pub async fn banned_delete(State(st): State<AppState>, _admin: AuthUser, Path(id): Path<i64>) -> JsonResult<()> {
    let r = sqlx::query("DELETE FROM t_banned_word WHERE id=?").bind(id).execute(&st.pool).await?;
    if r.rows_affected() > 0 { ok_empty_msg("删除成功") } else { Err(AppError::biz("删除失败，记录不存在")) }
}

pub async fn banned_count(State(st): State<AppState>, _admin: AuthUser) -> JsonResult<i64> {
    let n = row_i64(&sqlx::query("SELECT COUNT(*) FROM t_banned_word").fetch_one(&st.pool).await?, 0);
    ok(n)
}

// ---------- operation log ----------
pub async fn oplog_page(State(st): State<AppState>, _admin: AuthUser, Query(q): Query<PageQ>) -> JsonResult<Page<Value>> {
    let (current, size, offset) = clamp_page(q.page_num, q.page_size);
    let mut wh = String::from("WHERE 1=1");
    if q.action.as_deref().map(|s| !s.is_empty()).unwrap_or(false) { wh.push_str(" AND action = ?"); }
    if q.start_date.is_some() { wh.push_str(" AND create_time >= ?"); }
    if q.end_date.is_some() { wh.push_str(" AND create_time <= ?"); }
    let csql = format!("SELECT COUNT(*) FROM t_operation_log {wh}");
    let mut cq = sqlx::query(&csql);
    if let Some(a) = q.action.as_deref().filter(|s| !s.is_empty()) { cq = cq.bind(a); }
    if let Some(s) = q.start_date.as_ref() { cq = cq.bind(s.clone()); }
    if let Some(s) = q.end_date.as_ref() {
        // Java: endDate.plusDays(1)
        let end = end_plus_day(s);
        cq = cq.bind(end);
    }
    let total = row_i64(&cq.fetch_one(&st.pool).await?, 0);
    let lsql = format!(
        "SELECT id, operator_id, operator_name, action, description, ip_address, method, url, params, create_time FROM t_operation_log {wh} ORDER BY create_time DESC LIMIT ? OFFSET ?");
    let mut lq = sqlx::query(&lsql);
    if let Some(a) = q.action.as_deref().filter(|s| !s.is_empty()) { lq = lq.bind(a); }
    if let Some(s) = q.start_date.as_ref() { lq = lq.bind(s.clone()); }
    if let Some(s) = q.end_date.as_ref() { lq = lq.bind(end_plus_day(s)); }
    let rows = lq.bind(size).bind(offset).fetch_all(&st.pool).await?;
    Ok(Json(crate::error::ApiBody::ok_msg("查询成功", Page::new(rows.iter().map(|r| Value::Object(row_to_json(r, &[]))).collect(), total, current, size))))
}

fn end_plus_day(s: &str) -> String {
    if let Ok(d) = chrono::NaiveDate::parse_from_str(&s[..s.len().min(10)], "%Y-%m-%d") {
        return (d + chrono::Duration::days(1)).format("%Y-%m-%d").to_string();
    }
    s.to_string()
}

pub async fn oplog_clean(State(st): State<AppState>, _admin: AuthUser) -> JsonResult<()> {
    let cutoff = (chrono::Local::now() - chrono::Duration::days(30)).format("%Y-%m-%d %H:%M:%S").to_string();
    sqlx::query("DELETE FROM t_operation_log WHERE create_time < ?").bind(&cutoff).execute(&st.pool).await?;
    ok_empty_msg("已清理30天前的日志")
}
