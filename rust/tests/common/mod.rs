#![allow(dead_code)]
use axum::body::Body;
use axum::http::{Request, StatusCode};
use http_body_util::BodyExt;
use news_summary_system::config::Config;
use news_summary_system::state::AppState;
use news_summary_system::{app_with_state, init_tracing};
use serde_json::{json, Value};
use std::sync::{Mutex, Once, OnceLock};
use tower::ServiceExt;

static TRACE: Once = Once::new();
static PWD_HASH: OnceLock<String> = OnceLock::new();

pub const PWD: &str = "secret123";

pub fn pwd_hash() -> &'static str {
    PWD_HASH.get_or_init(|| bcrypt::hash(PWD, 4).expect("hash"))
}

pub struct TestApp {
    pub app: axum::Router,
    pub state: AppState,
    pub alice_id: i64,
    pub bob_id: i64,
    pub admin_id: i64,
    pub dir: tempfile::TempDir,
}

pub async fn setup() -> TestApp {
    setup_with_script(DEFAULT_SCRIPT).await
}

pub const DEFAULT_SCRIPT: &str = r#"import sys,json
d=json.loads(sys.stdin.read())
print(json.dumps({
  'summary_text': '国家统计局发布最新数据。经济运行总体平稳，结构持续优化。',
  'sentences':[
    {'index':1,'text':'国家统计局发布最新数据。','score':0.31,'final_score':0.40},
    {'index':3,'text':'经济运行总体平稳，结构持续优化。','score':0.22,'final_score':0.29}
  ],
  'keywords':[{'word':'统计局','weight':0.9,'rank':1},{'word':'经济','weight':0.7,'rank':2}],
  'similarity_matrix':{'size':2,'labels':['S1','S2'],'data':[[0,1,0.37]],'edge_count':1},
  'total_sentences':5,'iterations':12
}))
"#;

pub async fn setup_with_script(body: &str) -> TestApp {
    TRACE.call_once(|| {
        init_tracing();
    });
    sqlx::any::install_default_drivers();
    let dir = tempfile::tempdir().unwrap();
    let db = dir.path().join("test.db");
    let script = dir.path().join("fake.py");
    std::fs::write(&script, body).unwrap();
    let cfg = Config {
        database_url: format!("sqlite://{}?mode=rwc", db.display()),
        jwt_secret: "test-secret-only-for-unit-tests-0123456789abcdef".into(),
        jwt_expiration_ms: 86_400_000,
        port: 0,
        cors_origins: vec!["http://localhost:8089".into()],
        python: "python3".into(),
        script,
        timeout_secs: 10,
    };
    let state = AppState::connect(cfg).await.expect("db");
    let alice_id = create_user(&state, "alice", 0).await;
    let bob_id = create_user(&state, "bob", 0).await;
    let admin_id = create_user(&state, "admin", 1).await;
    let app = app_with_state(state.clone()).await;
    TestApp { app, state, alice_id, bob_id, admin_id, dir }
}

async fn create_user(st: &AppState, name: &str, role: i64) -> i64 {
    let now = news_summary_system::config::now_str();
    st.last_id_after(
        sqlx::query("INSERT INTO t_user (username, password, real_name, role, status, create_time, deleted) VALUES (?,?,?,?,0,?,0)")
            .bind(name)
            .bind(pwd_hash())
            .bind(name)
            .bind(role)
            .bind(&now),
    )
    .await
    .unwrap()
}

impl TestApp {
    pub async fn call(&self, req: Request<Body>) -> (StatusCode, Value) {
        let res = self.app.clone().oneshot(req).await.unwrap();
        let status = res.status();
        let bytes = res.into_body().collect().await.unwrap().to_bytes();
        let v = if bytes.is_empty() {
            json!({})
        } else {
            serde_json::from_slice(&bytes).unwrap_or_else(|_| json!({"_raw": String::from_utf8_lossy(&bytes)}))
        };
        (status, v)
    }

    pub async fn post_json(&self, path: &str, body: Value, token: Option<&str>) -> (StatusCode, Value) {
        let mut b = Request::builder().method("POST").uri(path).header("content-type", "application/json");
        if let Some(t) = token {
            b = b.header("authorization", t);
        }
        self.call(b.body(Body::from(body.to_string())).unwrap()).await
    }
    pub async fn put_json(&self, path: &str, body: Value, token: Option<&str>) -> JsonRet {
        self.put_json_inner(path, body, token).await
    }
    async fn put_json_inner(&self, path: &str, body: Value, token: Option<&str>) -> (StatusCode, Value) {
        let mut b = Request::builder().method("PUT").uri(path).header("content-type", "application/json");
        if let Some(t) = token {
            b = b.header("authorization", t);
        }
        self.call(b.body(Body::from(body.to_string())).unwrap()).await
    }
    pub async fn get(&self, path: &str, token: Option<&str>) -> (StatusCode, Value) {
        let mut b = Request::builder().method("GET").uri(path);
        if let Some(t) = token {
            b = b.header("authorization", t);
        }
        self.call(b.body(Body::empty()).unwrap()).await
    }
    pub async fn delete(&self, path: &str, token: Option<&str>) -> (StatusCode, Value) {
        let mut b = Request::builder().method("DELETE").uri(path);
        if let Some(t) = token {
            b = b.header("authorization", t);
        }
        self.call(b.body(Body::empty()).unwrap()).await
    }
    pub async fn put(&self, path: &str, token: Option<&str>) -> (StatusCode, Value) {
        let mut b = Request::builder().method("PUT").uri(path);
        if let Some(t) = token {
            b = b.header("authorization", t);
        }
        self.call(b.body(Body::empty()).unwrap()).await
    }
    pub async fn login(&self, username: &str) -> String {
        let (_, v) = self
            .post_json("/api/auth/login", json!({"username": username, "password": PWD}), None)
            .await;
        if v["code"] != 200 {
            panic!("login failed: {v}");
        }
        v["data"]["token"].as_str().unwrap().to_string()
    }
}

type JsonRet = (StatusCode, Value);

pub fn text_news() -> &'static str {
    "新华社北京12月3日电 今天上午，国家统计局发布最新数据。数据显示，前三季度国内生产总值同比增长。专家表示，经济运行总体平稳，结构持续优化。下一步将继续加大政策支持力度，推动高质量发展。"
}

pub fn req(title: &str) -> Value {
    json!({"text": text_news(), "title": title, "sentenceCount": 2, "category": "财经"})
}

pub fn url_lock() -> std::sync::MutexGuard<'static, ()> {
    static M: Mutex<()> = Mutex::new(());
    M.lock().unwrap_or_else(|e| e.into_inner())
}
