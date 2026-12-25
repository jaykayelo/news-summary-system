use crate::config::Config;
use crate::util::url_safety::Resolver;
use anyhow::{Context, Result};
use sqlx::any::AnyPoolOptions;
use sqlx::AnyPool;
use std::time::Duration;

#[derive(Clone)]
pub struct AppState {
    pub pool: AnyPool,
    pub cfg: Config,
    pub resolver: Resolver,
    pub is_sqlite: bool,
}

impl AppState {
    pub async fn connect(cfg: Config) -> Result<Self> {
        let pool = AnyPoolOptions::new()
            .max_connections(10)
            .acquire_timeout(Duration::from_secs(10))
            .connect(&cfg.database_url)
            .await
            .with_context(|| format!("连接数据库失败: {}", mask_url(&cfg.database_url)))?;
        if cfg.database_url.starts_with("sqlite:") {
            crate::db::init_sqlite(&pool).await?;
        }
        let is_sqlite = crate::db::is_sqlite_url(&cfg.database_url);
        Ok(Self { pool, cfg, resolver: crate::util::url_safety::default_resolver(), is_sqlite })
    }
}

fn mask_url(u: &str) -> String {
    // 避免把口令打到日志：只保留 scheme 与主机形态
    if let Ok(parsed) = url::Url::parse(u) {
        format!("{}://{}/**", parsed.scheme(), parsed.host_str().unwrap_or("-"))
    } else if let Some((a, _)) = u.split_once('@') {
        format!("{a}@***")
    } else {
        u.chars().take(32).collect::<String>() + "…"
    }
}

pub fn with_resolver(mut state: AppState, resolver: Resolver) -> AppState {
    state.resolver = resolver;
    state
}

pub fn sqlite_url(path: &std::path::Path) -> String {
    // sqlx: sqlite:// 后面是路径
    format!("sqlite://{}?mode=rwc", path.display())
}

pub async fn connect_sqlite_file(path: &std::path::Path, cfg: Config) -> Result<AppState> {
    let mut cfg = cfg;
    cfg.database_url = sqlite_url(path);
    AppState::connect(cfg).await
}
