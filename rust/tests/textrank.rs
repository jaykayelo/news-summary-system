use news_summary_system::textrank;
use serde_json::json;
use std::time::Duration;

fn with_script(body: &str) -> tempfile::NamedTempFile {
    let mut f = tempfile::Builder::new().suffix(".py").tempfile().unwrap();
    use std::io::Write;
    f.write_all(body.as_bytes()).unwrap();
    f.flush().unwrap();
    f
}

#[tokio::test]
async fn reads_params_from_stdin_and_parses_output() {
    let f = with_script("import sys,json\nd=json.loads(sys.stdin.read())\nprint('Building prefix dict...')\nprint(json.dumps({'summary_text': d['text'][:2], 'n': d['sentence_count']}))\n");
    let r = textrank::process("python3", f.path(), Duration::from_secs(10), &json!({"text":"引号\"和'空格 都没问题","sentence_count":3})).await.unwrap();
    assert_eq!(r.get("summary_text").unwrap().as_str().unwrap(), "引号");
    assert_eq!(r.get("n").unwrap().as_i64().unwrap(), 3);
}

#[tokio::test]
async fn error_field_becomes_exception() {
    let f = with_script("import json,sys\nprint(json.dumps({'error':'输入文本不能为空'}))\nsys.exit(1)\n");
    let e = textrank::process("python3", f.path(), Duration::from_secs(10), &json!({"text":""})).await.unwrap_err();
    assert!(e.message.contains("输入文本不能为空"), "{}", e.message);
}

#[tokio::test]
async fn crash_becomes_exception() {
    let f = with_script("raise RuntimeError('boom')\n");
    let e = textrank::process("python3", f.path(), Duration::from_secs(10), &json!({"text":"x"})).await.unwrap_err();
    assert!(e.message.contains("退出码"), "{}", e.message);
}

#[tokio::test]
async fn missing_script_becomes_exception() {
    let e = textrank::process("python3", std::path::Path::new("/nonexistent/x.py"), Duration::from_secs(5), &json!({})).await.unwrap_err();
    assert!(e.message.contains("找不到算法脚本"), "{}", e.message);
}
