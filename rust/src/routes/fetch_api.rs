use super::helpers::{ok, JsonResult};
use crate::auth::AuthUser;
use crate::error::AppError;
use crate::fetch;
use crate::state::AppState;
use axum::extract::{Multipart, State};
use axum::Json;
use serde::Deserialize;
use serde_json::{json, Value};

#[derive(Deserialize)]
pub struct FetchReq {
    pub url: Option<String>,
}

pub async fn fetch_url(State(st): State<AppState>, _user: AuthUser, Json(req): Json<FetchReq>) -> JsonResult<Value> {
    let url = req.url.unwrap_or_default();
    if url.trim().is_empty() {
        return Err(AppError::biz("网址不能为空")); // Java returns Result.error (500) when empty in controller, check() also 400 after trim? Controller checks first: Result.error("网址不能为空") → 500
    }
    let (title, content, url, cost) = fetch::fetch_url(&url, Some(&st.resolver)).await?;
    ok(json!({ "title": title, "content": content, "url": url, "costMs": cost }))
}

pub async fn fetch_file(State(_st): State<AppState>, _user: AuthUser, mut mp: Multipart) -> JsonResult<Value> {
    let mut found = false;
    let mut filename = String::new();
    let mut data = Vec::new();
    while let Some(field) = mp.next_field().await.map_err(|_| AppError::bad("请选择文件"))? {
        let name = field.name().unwrap_or("").to_string();
        if name != "file" && found {
            continue;
        }
        filename = field.file_name().unwrap_or("").to_string();
        data = field.bytes().await.map_err(|_| AppError::biz("读取文件失败"))?.to_vec();
        found = true;
    }
    if !found || data.is_empty() {
        return Err(AppError::bad("请选择文件"));
    }
    if data.len() as u64 > 5 * 1024 * 1024 {
        return Err(AppError::bad("文件不能超过5MB"));
    }
    let (title, content, truncated, length) = fetch::parse_upload(&filename, &data)?;
    ok(json!({ "title": title, "content": content, "truncated": truncated, "length": length }))
}
