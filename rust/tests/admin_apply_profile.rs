mod common;
use common::setup;
use axum::http::StatusCode;
use serde_json::json;
use sqlx::Row;

fn application(name: &str) -> serde_json::Value {
    json!({"username":name,"password":"applyPwd1","email":format!("{name}@example.com"),"realName":"申请人","reason":"负责内容审核与用户管理"})
}
fn i64_at(row: &sqlx::any::AnyRow, i: usize) -> i64 {
    row.try_get::<i64,_>(i).or_else(|_| row.try_get::<i32,_>(i).map(|x| x as i64)).unwrap_or(0)
}

#[tokio::test]
async fn apply_review_approve_then_login_as_admin() {
    let app = setup().await;
    let (_, a) = app.post_json("/api/admin-apply/apply", application("carol"), None).await;
    assert_eq!(a["code"], 200, "{a}");
    let apply_id = a["data"].as_i64().unwrap();

    let (_, pending) = app.post_json("/api/auth/login", json!({"username":"carol","password":"applyPwd1"}), None).await;
    assert!(pending["message"].as_str().unwrap().contains("审核中"), "{pending}");

    let alice = app.login("alice").await;
    let (s, _) = app.put(&format!("/api/admin-apply/review/{apply_id}?status=1"), Some(&alice)).await;
    assert_eq!(s, StatusCode::FORBIDDEN);

    let admin = app.login("admin").await;
    let (_, list) = app.get("/api/admin-apply/page", Some(&admin)).await;
    let raw = list.to_string();
    assert!(raw.contains("carol"));
    assert!(!raw.contains("password"));

    let (_, rv) = app.put(&format!("/api/admin-apply/review/{apply_id}?status=1"), Some(&admin)).await;
    assert_eq!(rv["code"], 200, "{rv}");
    let row = sqlx::query("SELECT reviewer_id FROM t_admin_apply WHERE id=?").bind(apply_id).fetch_one(&app.state.pool).await.unwrap();
    assert_eq!(i64_at(&row, 0), app.admin_id);

    let (_, ok) = app.post_json("/api/auth/login", json!({"username":"carol","password":"applyPwd1"}), None).await;
    assert_eq!(ok["data"]["role"], "admin", "{ok}");

    let (_, again) = app.put(&format!("/api/admin-apply/review/{apply_id}?status=2"), Some(&admin)).await;
    assert_ne!(again["code"], 200);
}

#[tokio::test]
async fn rejected_applicant_sees_reason_and_can_reapply() {
    let app = setup().await;
    let id = app.post_json("/api/admin-apply/apply", application("dave"), None).await.1["data"].as_i64().unwrap();
    let admin = app.login("admin").await;
    let _ = app.put(&format!("/api/admin-apply/review/{id}?status=2&reviewNote=资料不全"), Some(&admin)).await;
    let (_, msg) = app.post_json("/api/auth/login", json!({"username":"dave","password":"applyPwd1"}), None).await;
    let m = msg["message"].as_str().unwrap();
    assert!(m.contains("未通过") && m.contains("资料不全"), "{msg}");
    let (_, re) = app.post_json("/api/admin-apply/apply", application("dave"), None).await;
    assert_eq!(re["code"], 200, "{re}");
    let row = sqlx::query("SELECT status FROM t_admin_apply WHERE username='dave'").fetch_one(&app.state.pool).await.unwrap();
    assert_eq!(i64_at(&row, 0), 0);
    let row = sqlx::query("SELECT review_note FROM t_admin_apply WHERE username='dave'").fetch_one(&app.state.pool).await.unwrap();
    let note: Option<String> = row.try_get(0).ok();
    assert!(note.is_none() || note.as_deref()==Some(""));
}

#[tokio::test]
async fn apply_requires_reason_and_free_username() {
    let app = setup().await;
    let (_, no_reason) = app.post_json("/api/admin-apply/apply", json!({"username":"erin","password":"applyPwd1","email":"e@example.com"}), None).await;
    assert_eq!(no_reason["code"], 400);
    let (_, taken) = app.post_json("/api/admin-apply/apply", application("alice"), None).await;
    assert!(taken["message"].as_str().unwrap().contains("已被注册"), "{taken}");
}

#[tokio::test]
async fn profile_reads_and_updates_own_data() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (_, p) = app.get("/api/user/profile", Some(&token)).await;
    let p = &p["data"];
    assert_eq!(p["username"], "alice");
    assert!(p.get("password").is_none());
    let (_, bad) = app.put_json("/api/user/profile", json!({"phone":"12345"}), Some(&token)).await;
    assert_eq!(bad["code"], 400);
    let (_, ok) = app.put_json("/api/user/profile", json!({"nickname":"小艾","phone":"13800138000"}), Some(&token)).await;
    assert_eq!(ok["data"]["nickname"], "小艾");
    let row = sqlx::query("SELECT phone FROM t_user WHERE id=?").bind(app.alice_id).fetch_one(&app.state.pool).await.unwrap();
    let phone: String = row.try_get(0).unwrap();
    assert_eq!(phone, "13800138000");
    let _ = app.put_json("/api/user/profile", json!({"role":"1"}), Some(&token)).await;
    let row = sqlx::query("SELECT role FROM t_user WHERE id=?").bind(app.alice_id).fetch_one(&app.state.pool).await.unwrap();
    assert_eq!(i64_at(&row, 0), 0);
}

#[tokio::test]
async fn public_announcements_only_show_published_and_publisher_comes_from_token() {
    let app = setup().await;
    let admin = app.login("admin").await;
    let _ = app.post_json("/api/admin/announcements", json!({"title":"已发布","content":"内容","status":1,"publisherName":"伪造"}), Some(&admin)).await;
    let _ = app.post_json("/api/admin/announcements", json!({"title":"草稿","content":"内容","status":0}), Some(&admin)).await;
    let (_, list) = app.get("/api/announcement/list", None).await;
    let arr = list["data"].as_array().unwrap();
    assert_eq!(arr.len(), 1, "{list}");
    assert_eq!(arr[0]["title"], "已发布");
    assert_eq!(arr[0]["publisherName"], "admin");
    let alice = app.login("alice").await;
    let (s, r) = app.post_json("/api/admin/announcements", json!({"title":"x","content":"y"}), Some(&alice)).await;
    assert!(s == StatusCode::FORBIDDEN || r["code"]==403);
}
