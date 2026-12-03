use anyhow::{Context, Result};
use sqlx::AnyPool;

pub fn is_sqlite_url(url: &str) -> bool {
    let u = url.to_ascii_lowercase();
    u.starts_with("sqlite:") || u.starts_with("sqlite3:")
}

pub async fn init_sqlite(pool: &AnyPool) -> Result<()> {
    let sql = include_str!("../migrations/sqlite.sql");
    for stmt in split_sql(sql) {
        sqlx::query(&stmt)
            .execute(pool)
            .await
            .with_context(|| format!("执行 schema: {}", &stmt[..stmt.len().min(80)]))?;
    }
    Ok(())
}

fn split_sql(sql: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut buf = String::new();
    for line in sql.lines() {
        let t = line.trim();
        if t.is_empty() || t.starts_with("--") {
            continue;
        }
        buf.push_str(t);
        buf.push('\n');
        if t.ends_with(';') {
            let s = buf.trim().trim_end_matches(';').trim().to_string();
            if !s.is_empty() {
                out.push(s);
            }
            buf.clear();
        }
    }
    if !buf.trim().is_empty() {
        out.push(buf.trim().trim_end_matches(';').trim().to_string());
    }
    out
}
