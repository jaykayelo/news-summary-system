mod common;
use common::setup;
use axum::http::StatusCode;
use serde_json::json;
use sqlx::Row;

#[tokio::test]
async fn protected_api_without_token_is_401() {
    let app = setup().await;
    let (s, _) = app.get("/api/history/page", None).await;
    assert_eq!(s, StatusCode::UNAUTHORIZED);
    let (s, _) = app.get("/api/auth/info", None).await;
    assert_eq!(s, StatusCode::UNAUTHORIZED);
}

#[tokio::test]
async fn forged_user_id_header_is_ignored() {
    let app = setup().await;
    let req = axum::http::Request::builder()
        .method("GET").uri("/api/history/page")
        .header("X-User-Id", app.admin_id.to_string())
        .body(axum::body::Body::empty()).unwrap();
    let (s, _) = app.call(req).await;
    assert_eq!(s, StatusCode::UNAUTHORIZED);
}

#[tokio::test]
async fn tampered_token_is_401() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (s, _) = app.get("/api/auth/info", Some(&(token.clone() + "x"))).await;
    assert_eq!(s, StatusCode::UNAUTHORIZED);
    let (s, _) = app.get("/api/auth/info", Some("Bearer not.a.jwt")).await;
    assert_eq!(s, StatusCode::UNAUTHORIZED);
}

#[tokio::test]
async fn normal_user_cannot_use_admin_apis() {
    let app = setup().await;
    let token = app.login("alice").await;
    for url in ["/api/admin/users","/api/admin/records","/api/admin-apply/page","/api/operation-log/page","/api/banned-word/page","/api/banned-word/count","/api/admin/stopwords"] {
        let (s, _) = app.get(url, Some(&token)).await;
        assert_eq!(s, StatusCode::FORBIDDEN, "{url}");
    }
}

#[tokio::test]
async fn normal_user_can_still_check_banned_words() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (_, v) = app.post_json("/api/banned-word/check", json!({"text":"正常内容"}), Some(&token)).await;
    assert_eq!(v["code"], 200);
}

#[tokio::test]
async fn admin_can_use_admin_apis_and_passwords_are_never_returned() {
    let app = setup().await;
    let token = app.login("admin").await;
    let (s, v) = app.get("/api/admin/users", Some(&token)).await;
    assert_eq!(s, StatusCode::OK);
    let raw = v.to_string();
    assert!(raw.contains("alice"));
    assert!(!raw.contains("password"));
    assert!(!raw.contains("$2a$") && !raw.contains("$2b$"));
}

#[tokio::test]
async fn disabled_user_token_stops_working_immediately() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (s, _) = app.get("/api/auth/info", Some(&token)).await;
    assert_eq!(s, StatusCode::OK);
    sqlx::query("UPDATE t_user SET status = 1 WHERE id = ?").bind(app.alice_id).execute(&app.state.pool).await.unwrap();
    let (s, _) = app.get("/api/auth/info", Some(&token)).await;
    assert_eq!(s, StatusCode::UNAUTHORIZED);
}

#[tokio::test]
async fn demoted_admin_loses_access_with_old_token() {
    let app = setup().await;
    let token = app.login("admin").await;
    sqlx::query("UPDATE t_user SET role = 0 WHERE id = ?").bind(app.admin_id).execute(&app.state.pool).await.unwrap();
    let (s, _) = app.get("/api/admin/users", Some(&token)).await;
    assert_eq!(s, StatusCode::FORBIDDEN);
}

#[tokio::test]
async fn register_ignores_role_field_and_validates_input() {
    let app = setup().await;
    let (_, v) = app.post_json("/api/auth/register", json!({"username":"mallory","password":"secret123","email":"m@example.com","role":1}), None).await;
    assert_eq!(v["code"], 200);
    let row = sqlx::query("SELECT role FROM t_user WHERE username='mallory'").fetch_one(&app.state.pool).await.unwrap();
    let role: i64 = row.try_get(0).or_else(|_| row.try_get::<i32,_>(0).map(|x| x as i64)).unwrap();
    assert_eq!(role, 0);
    let (_, bad) = app.post_json("/api/auth/register", json!({"username":"x","password":"1"}), None).await;
    assert_eq!(bad["code"], 400);
}

#[tokio::test]
async fn wrong_password_and_unknown_user_give_same_message() {
    let app = setup().await;
    let (_, a) = app.post_json("/api/auth/login", json!({"username":"alice","password":"nope"}), None).await;
    let (_, b) = app.post_json("/api/auth/login", json!({"username":"nobody","password":"nope"}), None).await;
    assert_eq!(a["message"], b["message"]);
    assert_eq!(a["message"], "用户名或密码错误");
}

#[tokio::test]
async fn change_password_validates_old_and_new() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (_, weak) = app.put_json("/api/auth/password", json!({"oldPassword":"secret123","newPassword":"123"}), Some(&token)).await;
    assert_eq!(weak["code"], 400);
    let (_, wrong) = app.put_json("/api/auth/password", json!({"oldPassword":"bad","newPassword":"newsecret1"}), Some(&token)).await;
    assert_eq!(wrong["code"], 400);
    let (_, ok) = app.put_json("/api/auth/password", json!({"oldPassword":"secret123","newPassword":"newsecret1"}), Some(&token)).await;
    assert_eq!(ok["code"], 200);
    let (_, relogin) = app.post_json("/api/auth/login", json!({"username":"alice","password":"newsecret1"}), None).await;
    assert_eq!(relogin["code"], 200);
}
