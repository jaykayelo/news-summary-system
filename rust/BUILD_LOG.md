# 构建与测试记录

环境：Linux x86_64，`rustc 1.98.1 (48a229cea 2026-09-01)`，时间 2026-12-03（Asia/Singapore，UTC+8）。

## cargo test

对照 Java `backend/src/test` 的 34 个用例全部通过（SQLite 文件库 + 临时假 Python 脚本，不依赖 MySQL / 外网）：

| 测试文件 | 通过 |
| --- | --- |
| tests/auth_security.rs | 11 |
| tests/summary_flow.rs | 7 |
| tests/admin_apply_profile.rs | 5 |
| tests/url_safety.rs | 3 |
| tests/document.rs | 4 |
| tests/textrank.rs | 4 |
| **合计** | **34** |

`cargo test` 退出码 0。

## cargo clippy

```
cargo clippy --all-targets -- -D warnings
    Finished `dev` profile [unoptimized + debuginfo] target(s) in 1.52s
```

无 warning、无 error。

## cargo build --release

`Cargo.toml` 中 release：`lto = true`，`codegen-units = 1`，`strip = true`。

```
Finished `release` profile [optimized] target(s) in 2m 01s
```

产物 `target/release/news-summary-system` 大小 **10,898,600** 字节（不提交 `target/`）。
