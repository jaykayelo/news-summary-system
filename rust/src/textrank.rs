use crate::error::AppError;
use serde_json::{Map, Value};
use std::path::Path;
use std::process::Stdio;
use std::time::Duration;
use tokio::io::AsyncWriteExt;
use tokio::process::Command;

pub async fn process(
    python: &str,
    script: &Path,
    timeout: Duration,
    params: &Value,
) -> Result<Map<String, Value>, AppError> {
    if !script.is_file() {
        return Err(AppError::algo(format!("找不到算法脚本：{}", script.display())));
    }
    let input = serde_json::to_vec(params).map_err(|_| AppError::system())?;
    let mut child = Command::new(python)
        .arg(script)
        .arg("--stdin-json")
        .stdin(Stdio::piped())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped())
        .kill_on_drop(true)
        .spawn()
        .map_err(|e| AppError::algo(format!("无法启动 Python（{python}）：{e}")))?;

    if let Some(mut stdin) = child.stdin.take() {
        stdin.write_all(&input).await.map_err(|e| AppError::algo(format!("算法调用异常：{e}")))?;
        drop(stdin);
    }

    let wait = child.wait_with_output();
    let output = tokio::time::timeout(timeout, wait)
        .await
        .map_err(|_| AppError::algo(format!("算法执行超时（{} 秒）", timeout.as_secs())))?
        .map_err(|e| AppError::algo(format!("算法调用异常：{e}")))?;

    let stdout = String::from_utf8_lossy(&output.stdout);
    let stderr = String::from_utf8_lossy(&output.stderr);
    let root = parse(stdout.trim());
    if let Some(obj) = &root {
        if let Some(err) = obj.get("error") {
            let msg = err.as_str().map(|s| s.to_string()).unwrap_or_else(|| err.to_string());
            return Err(AppError::algo(msg));
        }
    }
    if !output.status.success() || root.is_none() {
        let tail = if stderr.len() > 300 { &stderr[stderr.len() - 300..] } else { &stderr };
        tracing::error!("[TextRank] 退出码 {:?}，stderr: {}", output.status.code(), tail);
        let code = output.status.code().unwrap_or(-1);
        return Err(AppError::algo(format!("Python 脚本执行失败（退出码 {code}）")));
    }
    let root = root.unwrap();
    if root.get("summary_text").and_then(|v| v.as_str()).is_none() {
        return Err(AppError::algo("算法输出缺少 summary_text"));
    }
    Ok(root)
}

/// 脚本可能在 JSON 前打印 jieba 加载提示，取第一个 { 到最后一个 }
pub fn parse(stdout: &str) -> Option<Map<String, Value>> {
    let start = stdout.find('{')?;
    let end = stdout.rfind('}')?;
    if end <= start {
        return None;
    }
    serde_json::from_str::<Value>(&stdout[start..=end])
        .ok()
        .and_then(|v| v.as_object().cloned())
}
