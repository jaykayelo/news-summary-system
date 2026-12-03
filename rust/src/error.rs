use axum::http::StatusCode;
use axum::response::{IntoResponse, Response};
use axum::Json;
use serde::Serialize;

/// 与 Java `Result` 对齐的统一响应。鉴权失败使用真实 HTTP 401/403，其余保持 HTTP 200、用 body.code 区分（与前端和 Java 测试一致）。
#[derive(Debug, Serialize)]
pub struct ApiBody<T: Serialize> {
    pub code: i32,
    pub message: String,
    pub data: Option<T>,
}

impl<T: Serialize> ApiBody<T> {
    pub fn ok(data: T) -> Self {
        Self { code: 200, message: "操作成功".into(), data: Some(data) }
    }
    pub fn ok_msg(message: impl Into<String>, data: T) -> Self {
        Self { code: 200, message: message.into(), data: Some(data) }
    }
}

pub fn ok_empty() -> ApiBody<()> {
    ApiBody { code: 200, message: "操作成功".into(), data: None }
}

pub fn ok_msg_empty(message: impl Into<String>) -> ApiBody<()> {
    ApiBody { code: 200, message: message.into(), data: None }
}

#[derive(Debug)]
pub struct AppError {
    pub http: StatusCode,
    pub code: i32,
    pub message: String,
}

impl AppError {
    pub fn unauthorized(msg: impl Into<String>) -> Self {
        Self { http: StatusCode::UNAUTHORIZED, code: 401, message: msg.into() }
    }
    pub fn forbidden(msg: impl Into<String>) -> Self {
        Self { http: StatusCode::FORBIDDEN, code: 403, message: msg.into() }
    }
    pub fn bad(msg: impl Into<String>) -> Self {
        Self { http: StatusCode::OK, code: 400, message: msg.into() }
    }
    pub fn not_found(msg: impl Into<String>) -> Self {
        Self { http: StatusCode::OK, code: 404, message: msg.into() }
    }
    pub fn algo(msg: impl Into<String>) -> Self {
        Self { http: StatusCode::OK, code: 502, message: format!("摘要算法执行失败：{}", msg.into()) }
    }
    /// 对应 Java RuntimeException → HTTP 200 / code 500
    pub fn biz(msg: impl Into<String>) -> Self {
        Self { http: StatusCode::OK, code: 500, message: msg.into() }
    }
    pub fn system() -> Self {
        Self { http: StatusCode::OK, code: 500, message: "系统繁忙，请稍后重试".into() }
    }
}

impl From<sqlx::Error> for AppError {
    fn from(e: sqlx::Error) -> Self {
        tracing::error!("sql: {e}");
        AppError::system()
    }
}

impl IntoResponse for AppError {
    fn into_response(self) -> Response {
        let body = ApiBody::<()> { code: self.code, message: self.message, data: None };
        (self.http, Json(body)).into_response()
    }
}

pub type ApiResult<T> = Result<T, AppError>;
