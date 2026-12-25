use anyhow::{bail, Result};
use std::env;
use std::path::PathBuf;

#[derive(Clone, Debug)]
pub struct Config {
    pub database_url: String,
    pub jwt_secret: String,
    pub jwt_expiration_ms: i64,
    pub port: u16,
    pub cors_origins: Vec<String>,
    pub python: String,
    pub script: PathBuf,
    pub timeout_secs: u64,
}

impl Config {
    pub fn from_env() -> Result<Self> {
        let database_url = env::var("DATABASE_URL").unwrap_or_else(|_| "sqlite://data.db?mode=rwc".into());
        let jwt_secret = env::var("JWT_SECRET").unwrap_or_else(|_| "change-me-in-production".into());
        if jwt_secret.len() < 8 {
            bail!("JWT_SECRET 至少 8 个字符");
        }
        let port = env::var("PORT")
            .ok()
            .and_then(|s| s.parse().ok())
            .unwrap_or(8080);
        let cors_origins = env::var("CORS_ORIGINS")
            .unwrap_or_else(|_| {
                "http://localhost:8089,http://127.0.0.1:8089,http://localhost:5173".into()
            })
            .split(',')
            .map(|s| s.trim().to_string())
            .filter(|s| !s.is_empty())
            .collect();
        let python = env::var("TEXTRANK_PYTHON").unwrap_or_else(|_| "python3".into());
        let script = env::var("TEXTRANK_SCRIPT")
            .map(PathBuf::from)
            .unwrap_or_else(|_| PathBuf::from("../backend/algorithm/textrank_algorithm.py"));
        let timeout_secs = env::var("TEXTRANK_TIMEOUT_SECS")
            .ok()
            .and_then(|s| s.parse().ok())
            .unwrap_or(30);
        Ok(Self {
            database_url,
            jwt_secret,
            jwt_expiration_ms: 86_400_000,
            port,
            cors_origins,
            python,
            script,
            timeout_secs,
        })
    }
}

pub fn now_str() -> String {
    chrono::Local::now().format("%Y-%m-%d %H:%M:%S").to_string()
}

pub fn clamp_page(page_num: i64, page_size: i64) -> (i64, i64, i64) {
    let size = page_size.clamp(1, 100);
    let current = page_num.max(1);
    let offset = (current - 1) * size;
    (current, size, offset)
}

pub fn like_contains(s: &str) -> String {
    let escaped = s.replace('\\', "\\\\").replace('%', "\\%").replace('_', "\\_");
    format!("%{escaped}%")
}
