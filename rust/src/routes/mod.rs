mod admin;
mod auth_api;
mod fetch_api;
mod helpers;
mod summary_api;

use crate::auth::auth_middleware;
use crate::state::AppState;
use axum::extract::DefaultBodyLimit;
use axum::http::{header, HeaderValue, Method};
use axum::middleware;
use axum::routing::{delete, get, post, put};
use axum::Router;
use std::time::Duration;
use tower_http::cors::{AllowOrigin, CorsLayer};
use tower_http::trace::TraceLayer;

pub fn app(state: AppState) -> Router {
    let origins: Vec<HeaderValue> = state
        .cfg
        .cors_origins
        .iter()
        .filter_map(|s| s.parse().ok())
        .collect();
    let cors = CorsLayer::new()
        .allow_origin(AllowOrigin::list(origins))
        .allow_methods([Method::GET, Method::POST, Method::PUT, Method::DELETE, Method::OPTIONS])
        .allow_headers([
            header::AUTHORIZATION,
            header::CONTENT_TYPE,
            header::ACCEPT,
            header::ORIGIN,
            header::HeaderName::from_static("x-requested-with"),
        ])
        .allow_credentials(true)
        .max_age(Duration::from_secs(3600));

    let api = Router::new()
        .route("/auth/login", post(auth_api::login))
        .route("/auth/register", post(auth_api::register))
        .route("/auth/info", get(auth_api::info))
        .route("/auth/password", put(auth_api::update_password))
        .route("/user/profile", get(auth_api::profile).put(auth_api::update_profile))
        .route("/announcement/list", get(admin::public_announcements))
        .route("/summary/generate", post(summary_api::generate))
        .route("/summary/history", get(summary_api::history))
        .route("/summary/stats", get(summary_api::stats))
        .route("/summary/{id}", get(summary_api::detail).delete(summary_api::delete_one))
        .route("/summary/{id}/export/txt", get(summary_api::export_txt))
        .route("/summary/{id}/export/json", get(summary_api::export_json))
        .route("/history/page", get(summary_api::history_page))
        .route("/history/score", put(summary_api::rate))
        .route("/history/{id}", get(summary_api::detail).delete(summary_api::delete_one))
        .route("/fetch/url", post(fetch_api::fetch_url))
        .route("/fetch/file", post(fetch_api::fetch_file))
        .route("/admin-apply/apply", post(admin::apply))
        .route("/admin-apply/review/{id}", put(admin::review))
        .route("/admin-apply/page", get(admin::apply_page))
        .route("/admin-apply/{id}", get(admin::apply_detail).delete(admin::apply_delete))
        .route("/admin/users", get(admin::users_page))
        .route("/admin/users/{id}/status", put(admin::user_status))
        .route("/admin/users/{id}", delete(admin::user_delete))
        .route("/admin/records", get(admin::records_page))
        .route("/admin/records/stats", get(admin::records_stats))
        .route("/admin/announcements", get(admin::announcements_all).post(admin::announcement_save))
        .route("/admin/announcements/{id}", delete(admin::announcement_delete))
        .route("/admin/announcements/{id}/status", put(admin::announcement_status))
        .route("/admin/stopwords", get(admin::stopwords_page).post(admin::stopword_add))
        .route("/admin/stopwords/search", get(admin::stopwords_search))
        .route("/admin/stopwords/batch", post(admin::stopwords_batch))
        .route("/admin/stopwords/{id}", delete(admin::stopword_delete))
        .route("/banned-word/batch", post(admin::banned_batch))
        .route("/banned-word/check", post(admin::banned_check))
        .route("/banned-word/page", get(admin::banned_page))
        .route("/banned-word/count", get(admin::banned_count))
        .route("/banned-word", post(admin::banned_add))
        .route("/banned-word/{id}", delete(admin::banned_delete))
        .route("/operation-log/page", get(admin::oplog_page))
        .route("/operation-log/clean", delete(admin::oplog_clean))
        .layer(middleware::from_fn_with_state(state.clone(), auth_middleware));

    Router::new()
        .nest("/api", api)
        .layer(DefaultBodyLimit::max(6 * 1024 * 1024))
        .layer(TraceLayer::new_for_http())
        .layer(cors)
        .with_state(state)
}
