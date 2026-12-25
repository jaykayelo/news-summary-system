use crate::error::{ApiBody, AppError};
use crate::state::AppState;
use axum::Json;
use regex::Regex;
use serde::Serialize;
use sqlx::any::AnyRow;
use sqlx::{AnyPool, Column, Executor, Row};
use std::sync::OnceLock;

pub type JsonResult<T> = Result<Json<ApiBody<T>>, AppError>;

pub fn ok<T: Serialize>(data: T) -> JsonResult<T> {
    Ok(Json(ApiBody::ok(data)))
}
pub fn ok_msg<T: Serialize>(msg: impl Into<String>, data: T) -> JsonResult<T> {
    Ok(Json(ApiBody::ok_msg(msg, data)))
}
pub fn ok_empty_msg(msg: impl Into<String>) -> JsonResult<()> {
    Ok(Json(ApiBody { code: 200, message: msg.into(), data: None }))
}

#[derive(Serialize)]
pub struct Page<T: Serialize> {
    pub records: Vec<T>,
    pub total: i64,
    pub size: i64,
    pub current: i64,
    pub pages: i64,
    #[serde(rename = "pageNum")]
    pub page_num: i64,
    #[serde(rename = "pageSize")]
    pub page_size: i64,
}

impl<T: Serialize> Page<T> {
    pub fn new(records: Vec<T>, total: i64, current: i64, size: i64) -> Self {
        let pages = if size <= 0 { 0 } else { (total + size - 1) / size };
        Self { records, total, size, current, pages, page_num: current, page_size: size }
    }
}

pub async fn insert_id<'a>(
    pool: &AnyPool,
    is_sqlite: bool,
    query: sqlx::query::Query<'a, sqlx::Any, sqlx::any::AnyArguments<'a>>,
) -> Result<i64, AppError> {
    let mut conn = pool.acquire().await?;
    query.execute(&mut *conn).await?;
    let sql = if is_sqlite { "SELECT last_insert_rowid()" } else { "SELECT LAST_INSERT_ID()" };
    let row = conn.fetch_one(sqlx::query(sql)).await?;
    Ok(row_i64(&row, 0))
}

pub fn row_i64(row: &AnyRow, idx: usize) -> i64 {
    if let Ok(v) = row.try_get::<i64, _>(idx) {
        return v;
    }
    if let Ok(v) = row.try_get::<i32, _>(idx) {
        return v as i64;
    }
    if let Ok(v) = row.try_get::<Option<i64>, _>(idx) {
        return v.unwrap_or(0);
    }
    if let Ok(v) = row.try_get::<Option<i32>, _>(idx) {
        return v.unwrap_or(0) as i64;
    }
    0
}

pub fn row_opt_i64(row: &AnyRow, idx: usize) -> Option<i64> {
    if let Ok(v) = row.try_get::<Option<i64>, _>(idx) {
        return v;
    }
    if let Ok(v) = row.try_get::<Option<i32>, _>(idx) {
        return v.map(|x| x as i64);
    }
    if let Ok(v) = row.try_get::<i64, _>(idx) {
        return Some(v);
    }
    if let Ok(v) = row.try_get::<i32, _>(idx) {
        return Some(v as i64);
    }
    None
}

pub fn row_str(row: &AnyRow, idx: usize) -> Option<String> {
    row.try_get::<Option<String>, _>(idx).ok().flatten()
        .or_else(|| row.try_get::<String, _>(idx).ok())
}

pub fn row_f64(row: &AnyRow, idx: usize) -> Option<f64> {
    row.try_get::<Option<f64>, _>(idx).ok().flatten()
        .or_else(|| row.try_get::<f64, _>(idx).ok())
        .or_else(|| row.try_get::<Option<f32>, _>(idx).ok().flatten().map(|v| v as f64))
}

pub fn row_to_json(row: &AnyRow, skip: &[&str]) -> serde_json::Map<String, serde_json::Value> {
    let mut m = serde_json::Map::new();
    for col in row.columns() {
        let name = col.name();
        if skip.iter().any(|s| s.eq_ignore_ascii_case(name)) {
            continue;
        }
        let key = snake_to_camel(name);
        let idx = col.ordinal();
        let val = if let Ok(v) = row.try_get::<Option<String>, _>(idx) {
            match v {
                None => serde_json::Value::Null,
                Some(s) => serde_json::Value::String(s),
            }
        } else if let Some(n) = row_opt_i64(row, idx) {
            serde_json::Value::Number(n.into())
        } else if let Some(f) = row_f64(row, idx) {
            serde_json::Number::from_f64(f).map(serde_json::Value::Number).unwrap_or(serde_json::Value::Null)
        } else {
            serde_json::Value::Null
        };
        m.insert(key, val);
    }
    m
}

pub fn snake_to_camel(s: &str) -> String {
    let mut out = String::new();
    let mut up = false;
    for c in s.chars() {
        if c == '_' {
            up = true;
        } else if up {
            out.extend(c.to_uppercase());
            up = false;
        } else {
            out.push(c);
        }
    }
    out
}

pub fn username_ok(s: &str) -> bool {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"^[\p{Han}A-Za-z0-9_]{3,20}$").unwrap());
    re.is_match(s)
}

pub fn email_ok(s: &str) -> bool {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"^[\w.+-]+@[\w-]+(\.[\w-]+)+$").unwrap());
    re.is_match(s)
}

pub fn phone_ok(s: &str) -> bool {
    static RE: OnceLock<Regex> = OnceLock::new();
    let re = RE.get_or_init(|| Regex::new(r"^1[3-9]\d{9}$").unwrap());
    re.is_match(s)
}

pub fn validate_register(username: &str, password: &str, email: Option<&str>, reason: Option<&str>, need_reason: bool) -> Result<(), AppError> {
    if username.is_empty() {
        return Err(AppError::bad("用户名不能为空"));
    }
    if !username_ok(username) {
        return Err(AppError::bad("用户名为3-20位字母、数字、下划线或汉字"));
    }
    if password.is_empty() {
        return Err(AppError::bad("密码不能为空"));
    }
    if !(6..=32).contains(&password.len()) {
        return Err(AppError::bad("密码长度为6-32位"));
    }
    if let Some(e) = email {
        if !e.is_empty() && !email_ok(e) {
            return Err(AppError::bad("邮箱格式不正确"));
        }
    }
    if let Some(r) = reason {
        if r.chars().count() > 500 {
            return Err(AppError::bad("申请理由不能超过500字"));
        }
    }
    if need_reason {
        let r = reason.unwrap_or("").trim();
        if r.chars().count() < 5 {
            return Err(AppError::bad("请填写申请理由（至少5个字）"));
        }
    }
    Ok(())
}

impl AppState {
    pub async fn last_id_after<'a>(
        &self,
        query: sqlx::query::Query<'a, sqlx::Any, sqlx::any::AnyArguments<'a>>,
    ) -> Result<i64, AppError> {
        insert_id(&self.pool, self.is_sqlite, query).await
    }
}
