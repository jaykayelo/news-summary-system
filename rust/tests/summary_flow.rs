mod common;
use common::{req, setup, setup_with_script, text_news};
use serde_json::json;
use sqlx::Row;

fn row_i64(row: &sqlx::any::AnyRow, i: usize) -> i64 {
    row.try_get::<i64,_>(i).or_else(|_| row.try_get::<i32,_>(i).map(|x| x as i64)).unwrap_or(0)
}

#[tokio::test]
async fn generate_stores_one_record_and_detail_replays_real_visualization() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (_, gen) = app.post_json("/api/summary/generate", req("统计局发布数据"), Some(&token)).await;
    assert_eq!(gen["code"], 200, "{gen}");
    let id = gen["data"]["recordId"].as_i64().unwrap();
    assert_eq!(gen["data"]["title"], "统计局发布数据");

    let (_, page) = app.get("/api/history/page", Some(&token)).await;
    assert_eq!(page["data"]["total"], 1);
    assert_eq!(page["data"]["records"][0]["id"], id);
    assert!(page["data"]["records"][0].get("resultJson").is_none());

    let (_, d) = app.get(&format!("/api/summary/{id}"), Some(&token)).await;
    let d = &d["data"];
    assert_eq!(d["hasVisualization"], true);
    assert_eq!(d["sentences"][0]["final_score"], 0.40);
    assert_eq!(d["similarityMatrix"]["data"][0][2], 0.37);
    assert_eq!(d["keywords"][0]["word"], "统计局");

    let _ = app.put(&format!("/api/history/score?id={id}&score=4"), Some(&token)).await;
    let row = sqlx::query("SELECT score FROM t_summary_record WHERE id=?").bind(id).fetch_one(&app.state.pool).await.unwrap();
    assert_eq!(row_i64(&row, 0), 4);
}

#[tokio::test]
async fn empty_title_falls_back_to_first_sentence() {
    let app = setup().await;
    let token = app.login("alice").await;
    let (_, gen) = app.post_json("/api/summary/generate", req(""), Some(&token)).await;
    assert!(gen["data"]["title"].as_str().unwrap().starts_with("新华社北京12月3日电"), "{gen}");
}

#[tokio::test]
async fn algorithm_failure_is_reported_and_nothing_is_saved() {
    let app = setup_with_script("import json,sys\nprint(json.dumps({'error':'Python 脚本执行失败（退出码 1）'}))\nsys.exit(1)\n").await;
    let token = app.login("alice").await;
    let (_, r) = app.post_json("/api/summary/generate", req("t"), Some(&token)).await;
    assert_eq!(r["code"], 502);
    assert!(r["message"].as_str().unwrap().contains("摘要算法执行失败"));
    let row = sqlx::query("SELECT COUNT(*) FROM t_summary_record").fetch_one(&app.state.pool).await.unwrap();
    assert_eq!(row_i64(&row, 0), 0);
}

#[tokio::test]
async fn text_length_is_validated() {
    let app = setup().await;
    let token = app.login("alice").await;
    let mut m = req("t");
    m["text"] = json!("太短");
    let (_, r) = app.post_json("/api/summary/generate", m, Some(&token)).await;
    assert_eq!(r["code"], 400);
}

#[tokio::test]
async fn users_cannot_see_or_touch_others_records() {
    let app = setup().await;
    let alice = app.login("alice").await;
    let id = app.post_json("/api/summary/generate", req("alice 的"), Some(&alice)).await.1["data"]["recordId"].as_i64().unwrap();
    let bob = app.login("bob").await;
    for url in [format!("/api/summary/{id}"), format!("/api/history/{id}"), format!("/api/summary/{id}/export/txt"), format!("/api/summary/{id}/export/json")] {
        let (_, r) = app.get(&url, Some(&bob)).await;
        assert_eq!(r["code"], 404, "{url}");
    }
    let (_, del) = app.delete(&format!("/api/history/{id}"), Some(&bob)).await;
    assert_eq!(del["code"], 404);
    let (_, rate) = app.put(&format!("/api/history/score?id={id}&score=1"), Some(&bob)).await;
    assert_eq!(rate["code"], 404);
    let row = sqlx::query("SELECT COUNT(*) FROM t_summary_record WHERE id=? AND score IS NULL").bind(id).fetch_one(&app.state.pool).await.unwrap();
    assert_eq!(row_i64(&row, 0), 1);
}

#[tokio::test]
async fn pagination_limits_rows_and_reports_total() {
    let app = setup().await;
    let now = news_summary_system::config::now_str();
    for i in 0..15 {
        let cat = if i % 2 == 0 { "财经" } else { "体育" };
        sqlx::query("INSERT INTO t_summary_record (user_id, title, original_text, summary_text, category, create_time) VALUES (?,?,?,?,?,?)")
            .bind(app.alice_id).bind(format!("第{i}条")).bind(format!("原文{i}")).bind(format!("摘要{i}")).bind(cat).bind(&now)
            .execute(&app.state.pool).await.unwrap();
    }
    sqlx::query("INSERT INTO t_summary_record (user_id, title, original_text, summary_text, create_time) VALUES (?,?,?,?,?)")
        .bind(app.bob_id).bind("bob").bind("x").bind("y").bind(&now)
        .execute(&app.state.pool).await.unwrap();
    let token = app.login("alice").await;
    let (_, p1) = app.get("/api/history/page?pageNum=1&pageSize=10", Some(&token)).await;
    assert_eq!(p1["data"]["records"].as_array().unwrap().len(), 10);
    assert_eq!(p1["data"]["total"], 15);
    let (_, p2) = app.get("/api/history/page?pageNum=2&pageSize=10", Some(&token)).await;
    assert_eq!(p2["data"]["records"].as_array().unwrap().len(), 5);
    let (_, cat) = app.get("/api/history/page?category=财经", Some(&token)).await;
    assert_eq!(cat["data"]["total"], 8);
}

#[tokio::test]
async fn legacy_record_without_result_json_says_no_visualization() {
    let app = setup().await;
    let now = news_summary_system::config::now_str();
    sqlx::query("INSERT INTO t_summary_record (user_id, title, original_text, summary_text, create_time) VALUES (?,?,?,?,?)")
        .bind(app.alice_id).bind("旧").bind("原文").bind("摘要").bind(&now)
        .execute(&app.state.pool).await.unwrap();
    let row = sqlx::query("SELECT id FROM t_summary_record WHERE title='旧'").fetch_one(&app.state.pool).await.unwrap();
    let id = row_i64(&row, 0);
    let token = app.login("alice").await;
    let (_, d) = app.get(&format!("/api/summary/{id}"), Some(&token)).await;
    let d = &d["data"];
    assert_eq!(d["hasVisualization"], false);
    assert!(d.get("similarityMatrix").is_none() || d["similarityMatrix"].is_null());
}

#[allow(dead_code)]
fn _keep(s: &str) { let _ = text_news(); let _ = s; }
