pub mod auth;
pub mod config;
pub mod db;
pub mod error;
pub mod fetch;
pub mod routes;
pub mod state;
pub mod textrank;
pub mod util;

use anyhow::{Context, Result};
use axum::Router;
use state::AppState;
use tokio::net::TcpListener;
use tracing_subscriber::{fmt, EnvFilter};

pub async fn run() -> Result<()> {
    init_tracing();
    sqlx::any::install_default_drivers();
    let cfg = config::Config::from_env()?;
    let state = AppState::connect(cfg.clone()).await?;
    let app = routes::app(state.clone());
    let addr = format!("0.0.0.0:{}", cfg.port);
    tracing::info!("news-summary-system listening on http://{addr}/api");
    let listener = TcpListener::bind(&addr)
        .await
        .with_context(|| format!("bind {addr}"))?;
    axum::serve(listener, app).await?;
    Ok(())
}

pub fn init_tracing() {
    let _ = fmt()
        .with_env_filter(EnvFilter::try_from_default_env().unwrap_or_else(|_| EnvFilter::new("info")))
        .try_init();
}

/// Build the HTTP app (used by integration tests).
pub async fn app_with_state(state: AppState) -> Router {
    routes::app(state)
}
