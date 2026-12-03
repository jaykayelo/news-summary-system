use crate::error::AppError;
use crate::state::AppState;
use axum::extract::{Request, State};
use axum::http::{Method, StatusCode};
use axum::middleware::Next;
use axum::response::{IntoResponse, Response};
use jsonwebtoken::{decode, encode, Algorithm, DecodingKey, EncodingKey, Header, Validation};
use serde::{Deserialize, Serialize};
use serde_json::Value;

#[derive(Clone, Debug)]
pub struct AuthUser {
    pub id: i64,
    pub username: String,
    pub role: String, // "admin" | "user"
}

#[derive(Debug, Serialize, Deserialize)]
struct Claims {
    sub: String,
    #[serde(rename = "userId")]
    user_id: i64,
    username: String,
    role: String,
    exp: i64,
    iat: i64,
}

pub fn generate_token(secret: &str, exp_ms: i64, user_id: i64, username: &str, role: &str) -> Result<String, AppError> {
    let now = chrono::Utc::now().timestamp();
    let claims = Claims {
        sub: username.to_string(),
        user_id,
        username: username.to_string(),
        role: role.to_string(), // "ADMIN" | "USER" 与 Java JwtUtil 一致
        iat: now,
        exp: now + (exp_ms / 1000).max(1),
    };
    encode(&Header::new(Algorithm::HS256), &claims, &EncodingKey::from_secret(secret.as_bytes()))
        .map_err(|_| AppError::system())
}

pub fn parse_and_validate(secret: &str, token: &str) -> Result<i64, AppError> {
    let mut validation = Validation::new(Algorithm::HS256);
    validation.validate_exp = true;
    validation.required_spec_claims.insert("exp".into());
    validation.set_required_spec_claims(&["exp"]);
    let data = decode::<Value>(token, &DecodingKey::from_secret(secret.as_bytes()), &validation)
        .map_err(|_| AppError::unauthorized("登录状态已失效，请重新登录"))?;
    let claims = data.claims;
    if claims.get("exp").is_none() {
        return Err(AppError::unauthorized("登录状态已失效，请重新登录"));
    }
    let uid = claims.get("userId").ok_or_else(|| AppError::unauthorized("登录状态已失效，请重新登录"))?;
    let id = if let Some(n) = uid.as_i64() {
        n
    } else if let Some(n) = uid.as_u64() {
        n as i64
    } else if let Some(s) = uid.as_str() {
        s.parse().map_err(|_| AppError::unauthorized("登录状态已失效，请重新登录"))?
    } else {
        return Err(AppError::unauthorized("登录状态已失效，请重新登录"));
    };
    Ok(id)
}

pub fn is_public(method: &Method, path: &str) -> bool {
    if *method == Method::OPTIONS {
        return true;
    }
    matches!(
        (method.as_str(), path),
        ("POST", "/auth/login") | ("POST", "/auth/register") | ("POST", "/admin-apply/apply") | ("GET", "/announcement/list")
    )
}

pub fn is_admin_path(path: &str) -> bool {
    if path == "/banned-word/check" {
        return false;
    }
    if path.starts_with("/admin/") || path == "/admin" {
        return true;
    }
    if path == "/admin-apply/page" || path.starts_with("/admin-apply/review/") {
        return true;
    }
    // /admin-apply/{id} 的查看与删除；申请提交不在此列
    if path.starts_with("/admin-apply/") && path != "/admin-apply/apply" {
        // review already handled; numeric id or other
        return true;
    }
    if path.starts_with("/operation-log/") || path == "/operation-log" {
        return true;
    }
    if path.starts_with("/banned-word") {
        return true;
    }
    false
}

pub fn path_within_api(uri_path: &str) -> &str {
    uri_path.strip_prefix("/api").unwrap_or(uri_path)
}

pub async fn auth_middleware(State(state): State<AppState>, mut req: Request, next: Next) -> Response {
    let method = req.method().clone();
    let path = path_within_api(req.uri().path()).to_string();
    if is_public(&method, &path) {
        return next.run(req).await;
    }

    let header = req
        .headers()
        .get(axum::http::header::AUTHORIZATION)
        .and_then(|v| v.to_str().ok())
        .map(|s| s.to_string());

    let token = match header {
        Some(h) if h.starts_with("Bearer ") => h[7..].trim().to_string(),
        _ => {
            return AppError::unauthorized("请先登录").into_response();
        }
    };

    let user_id = match parse_and_validate(&state.cfg.jwt_secret, &token) {
        Ok(id) => id,
        Err(e) => return e.into_response(),
    };

    let row = sqlx::query_as::<_, (i64, String, i64, i64, i64)>(
        "SELECT id, username, COALESCE(role,0), COALESCE(status,0), COALESCE(deleted,0) FROM t_user WHERE id = ?",
    )
    .bind(user_id)
    .fetch_optional(&state.pool)
    .await;

    let (id, username, role_n, status, deleted) = match row {
        Ok(Some(r)) => r,
        Ok(None) => return AppError::unauthorized("账号不存在或已被禁用").into_response(),
        Err(e) => {
            tracing::error!("auth db: {e}");
            return AppError::system().into_response();
        }
    };
    if deleted != 0 || status == 1 {
        return AppError::unauthorized("账号不存在或已被禁用").into_response();
    }
    let role = if role_n == 1 { "admin" } else { "user" };
    if is_admin_path(&path) && role != "admin" {
        return AppError {
            http: StatusCode::FORBIDDEN,
            code: 403,
            message: "需要管理员权限".into(),
        }
        .into_response();
    }
    req.extensions_mut().insert(AuthUser { id, username, role: role.into() });
    next.run(req).await
}

impl axum::extract::FromRequestParts<AppState> for AuthUser {
    type Rejection = AppError;
    async fn from_request_parts(
        parts: &mut axum::http::request::Parts,
        _state: &AppState,
    ) -> Result<Self, Self::Rejection> {
        parts
            .extensions
            .get::<AuthUser>()
            .cloned()
            .ok_or_else(|| AppError::unauthorized("请先登录"))
    }
}

pub fn hash_password(plain: &str) -> Result<String, AppError> {
    bcrypt::hash(plain, bcrypt::DEFAULT_COST).map_err(|_| AppError::system())
}

pub fn verify_password(plain: &str, hash: &str) -> bool {
    bcrypt::verify(plain, hash).unwrap_or(false)
}
