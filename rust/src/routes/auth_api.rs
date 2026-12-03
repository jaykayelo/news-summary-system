use super::helpers::{email_ok, ok, ok_empty_msg, phone_ok, validate_register, JsonResult};
use crate::auth::{generate_token, hash_password, verify_password, AuthUser};
use crate::config::now_str;
use crate::error::AppError;
use crate::state::AppState;
use axum::extract::State;
use axum::Json;
use serde::Deserialize;
use serde_json::{json, Value};

#[derive(Deserialize)]
pub struct LoginReq {
    pub username: Option<String>,
    pub password: Option<String>,
}

pub async fn login(State(st): State<AppState>, Json(req): Json<LoginReq>) -> JsonResult<Value> {
    let username = req.username.unwrap_or_default();
    let password = req.password.unwrap_or_default();
    let row = sqlx::query("SELECT id, username, password, real_name, nickname, role, status, deleted FROM t_user WHERE username = ?")
        .bind(&username)
        .fetch_optional(&st.pool)
        .await?;
    if let Some(row) = row {
        let deleted: i64 = super::helpers::row_i64(&row, 7);
        let status = super::helpers::row_i64(&row, 6);
        if deleted != 0 {
            return Err(AppError::biz("用户名或密码错误"));
        }
        let hash = super::helpers::row_str(&row, 2).unwrap_or_default();
        if !verify_password(&password, &hash) {
            return Err(AppError::biz("用户名或密码错误"));
        }
        if status == 1 {
            return Err(AppError::biz("账号已被禁用，请联系管理员"));
        }
        let id = super::helpers::row_i64(&row, 0);
        let uname = super::helpers::row_str(&row, 1).unwrap_or(username);
        let real = super::helpers::row_str(&row, 3);
        let nick = super::helpers::row_str(&row, 4);
        let role_n = super::helpers::row_i64(&row, 5);
        let jwt_role = if role_n == 1 { "ADMIN" } else { "USER" };
        let token = generate_token(&st.cfg.jwt_secret, st.cfg.jwt_expiration_ms, id, &uname, jwt_role)?;
        let data = json!({
            "token": format!("Bearer {token}"),
            "userId": id,
            "username": uname,
            "realName": real,
            "nickname": nick,
            "role": if role_n == 1 { "admin" } else { "user" },
        });
        return ok_msg_val("登录成功", data);
    }

    // 可能是待审/被拒的管理员申请
    if let Some(apply) = sqlx::query("SELECT status, review_note FROM t_admin_apply WHERE username = ?")
        .bind(&username)
        .fetch_optional(&st.pool)
        .await?
    {
        let status = super::helpers::row_i64(&apply, 0);
        if status == 0 {
            return Err(AppError::biz("管理员申请正在审核中，审核通过后即可登录"));
        }
        if status == 2 {
            let note = super::helpers::row_str(&apply, 1).unwrap_or_default();
            let extra = if note.is_empty() { String::new() } else { format!("（{note}）") };
            return Err(AppError::biz(format!("管理员申请未通过{extra}，可修改后重新申请")));
        }
    }
    Err(AppError::biz("用户名或密码错误"))
}

fn ok_msg_val(msg: &str, data: Value) -> JsonResult<Value> {
    ok_msg_owned(msg, data)
}
fn ok_msg_owned(msg: impl Into<String>, data: Value) -> JsonResult<Value> {
    Ok(Json(crate::error::ApiBody::ok_msg(msg, data)))
}

#[derive(Deserialize, Default)]
#[allow(dead_code)]
pub struct RegisterReq {
    pub username: Option<String>,
    pub password: Option<String>,
    #[serde(rename = "realName")]
    pub real_name: Option<String>,
    pub email: Option<String>,
    pub reason: Option<String>,
    pub role: Option<Value>,
}

pub async fn register(State(st): State<AppState>, Json(req): Json<RegisterReq>) -> JsonResult<i64> {
    let username = req.username.clone().unwrap_or_default();
    let password = req.password.clone().unwrap_or_default();
    validate_register(&username, &password, req.email.as_deref(), req.reason.as_deref(), false)?;
    if sqlx::query("SELECT id FROM t_user WHERE username = ?")
        .bind(&username)
        .fetch_optional(&st.pool)
        .await?
        .is_some()
    {
        return Err(AppError::biz("用户名已存在"));
    }
    if sqlx::query("SELECT id FROM t_admin_apply WHERE username = ? AND status = 0")
        .bind(&username)
        .fetch_optional(&st.pool)
        .await?
        .is_some()
    {
        return Err(AppError::biz("该用户名有待审核的管理员申请"));
    }
    let hash = hash_password(&password)?;
    let real = req.real_name.as_deref().filter(|s| !s.is_empty()).unwrap_or(&username);
    let email = req.email.clone();
    let now = now_str();
    let id = st
        .last_id_after(
            sqlx::query("INSERT INTO t_user (username, password, real_name, email, role, status, create_time, deleted) VALUES (?, ?, ?, ?, 0, 0, ?, 0)")
                .bind(&username)
                .bind(&hash)
                .bind(real)
                .bind(email)
                .bind(&now),
        )
        .await?;
    Ok(Json(crate::error::ApiBody::ok_msg("注册成功，请登录", id)))
}

pub async fn info(State(st): State<AppState>, user: AuthUser) -> JsonResult<Value> {
    profile_of(&st, user.id).await.map(|v| Json(crate::error::ApiBody::ok(v)))
}

pub async fn profile(State(st): State<AppState>, user: AuthUser) -> JsonResult<Value> {
    profile_of(&st, user.id).await.map(|v| Json(crate::error::ApiBody::ok(v)))
}

async fn profile_of(st: &AppState, user_id: i64) -> Result<Value, AppError> {
    let row = sqlx::query("SELECT id, username, real_name, nickname, email, phone, avatar_url, role, create_time FROM t_user WHERE id = ? AND COALESCE(deleted,0) = 0")
        .bind(user_id)
        .fetch_optional(&st.pool)
        .await?
        .ok_or_else(|| AppError::biz("用户不存在"))?;
    let username = super::helpers::row_str(&row, 1).unwrap_or_default();
    let nick = super::helpers::row_str(&row, 3);
    let nickname = if nick.as_deref().unwrap_or("").is_empty() { username.clone() } else { nick.unwrap() };
    let role_n = super::helpers::row_i64(&row, 7);
    let count_row = sqlx::query("SELECT COUNT(*) FROM t_summary_record WHERE user_id = ?")
        .bind(user_id)
        .fetch_one(&st.pool)
        .await?;
    let summary_count = super::helpers::row_i64(&count_row, 0);
    Ok(json!({
        "userId": super::helpers::row_i64(&row, 0),
        "username": username,
        "realName": super::helpers::row_str(&row, 2),
        "nickname": nickname,
        "email": super::helpers::row_str(&row, 4),
        "phone": super::helpers::row_str(&row, 5),
        "avatarUrl": super::helpers::row_str(&row, 6),
        "role": if role_n == 1 { "admin" } else { "user" },
        "createTime": super::helpers::row_str(&row, 8),
        "summaryCount": summary_count,
    }))
}

#[derive(Deserialize)]
pub struct PasswordReq {
    #[serde(rename = "oldPassword", default)]
    old_password: String,
    #[serde(rename = "newPassword", default)]
    new_password: String,
}

pub async fn update_password(State(st): State<AppState>, user: AuthUser, Json(req): Json<PasswordReq>) -> JsonResult<()> {
    if req.old_password.is_empty() || req.new_password.is_empty() {
        return Err(AppError::bad("密码不能为空"));
    }
    if !(6..=32).contains(&req.new_password.len()) {
        return Err(AppError::bad("新密码长度为6-32位"));
    }
    let row = sqlx::query("SELECT password FROM t_user WHERE id = ? AND COALESCE(deleted,0)=0")
        .bind(user.id)
        .fetch_optional(&st.pool)
        .await?
        .ok_or_else(|| AppError::biz("用户不存在"))?;
    let hash = super::helpers::row_str(&row, 0).unwrap_or_default();
    if !verify_password(&req.old_password, &hash) {
        return Err(AppError::bad("原密码错误"));
    }
    if verify_password(&req.new_password, &hash) {
        return Err(AppError::bad("新密码不能与原密码相同"));
    }
    let new_hash = hash_password(&req.new_password)?;
    sqlx::query("UPDATE t_user SET password = ? WHERE id = ?")
        .bind(&new_hash)
        .bind(user.id)
        .execute(&st.pool)
        .await?;
    ok_empty_msg("密码修改成功")
}

pub async fn update_profile(State(st): State<AppState>, user: AuthUser, Json(body): Json<Value>) -> JsonResult<Value> {
    // 只更新出现的字段；忽略 role
    let obj = body.as_object().cloned().unwrap_or_default();
    if let Some(v) = obj.get("nickname").and_then(|x| x.as_str()) {
        let v = v.trim();
        if v.chars().count() > 30 {
            return Err(AppError::bad("昵称不能超过30字"));
        }
        sqlx::query("UPDATE t_user SET nickname = ? WHERE id = ?").bind(v).bind(user.id).execute(&st.pool).await?;
    }
    if let Some(v) = obj.get("realName").and_then(|x| x.as_str()) {
        let v = v.trim();
        if v.chars().count() > 50 {
            return Err(AppError::bad("姓名不能超过50字"));
        }
        sqlx::query("UPDATE t_user SET real_name = ? WHERE id = ?").bind(v).bind(user.id).execute(&st.pool).await?;
    }
    if let Some(v) = obj.get("phone").and_then(|x| x.as_str()) {
        let v = v.trim();
        if !v.is_empty() && !phone_ok(v) {
            return Err(AppError::bad("手机号格式不正确"));
        }
        sqlx::query("UPDATE t_user SET phone = ? WHERE id = ?").bind(v).bind(user.id).execute(&st.pool).await?;
    }
    if let Some(v) = obj.get("email").and_then(|x| x.as_str()) {
        let v = v.trim();
        if !v.is_empty() && !email_ok(v) {
            return Err(AppError::bad("邮箱格式不正确"));
        }
        sqlx::query("UPDATE t_user SET email = ? WHERE id = ?").bind(v).bind(user.id).execute(&st.pool).await?;
    }
    if let Some(v) = obj.get("avatarUrl").and_then(|x| x.as_str()) {
        let v = v.trim();
        if !v.is_empty()
            && !(v.starts_with("https://") || v.starts_with("http://") || v.starts_with("data:image/"))
        {
            return Err(AppError::bad("头像地址不合法"));
        }
        if v.len() > 200_000 {
            return Err(AppError::bad("头像图片过大"));
        }
        sqlx::query("UPDATE t_user SET avatar_url = ? WHERE id = ?").bind(v).bind(user.id).execute(&st.pool).await?;
    }
    profile_of(&st, user.id).await.map(|v| Json(crate::error::ApiBody::ok(v)))
}

// silence unused import warning if any
#[allow(dead_code)]
fn _unused() {
    let _ = (ok::<Value>,);
}
