# 新闻摘要系统 · Rust 后端

用 Rust（axum + tokio + sqlx）重写了原 Spring Boot 非 ML 后端，HTTP 接口与 `backend/` 对齐，现有 Vue 前端（`frontend/`，「和纸与墨」v0.2）无需修改即可切换。TextRank 算法仍调用 `backend/algorithm/textrank_algorithm.py`，本目录不包含模型权重。

对照 Java 的实测对比见仓库根目录 [docs/rust-重构优势.md](../docs/rust-重构优势.md)。

## 运行

需要：Rust 1.85+（本机实测 1.98.1）、Python 3（跑 TextRank；生产环境需安装 jieba / scikit-learn / numpy）。

```bash
# SQLite（演示 / 测试）
export DATABASE_URL="sqlite://data.db?mode=rwc"
export JWT_SECRET="请换成足够长的随机串"
export PORT=8080
export CORS_ORIGINS="http://localhost:8089"
export TEXTRANK_PYTHON=python3
export TEXTRANK_SCRIPT=../backend/algorithm/textrank_algorithm.py
export TEXTRANK_TIMEOUT_SECS=30
cargo run --release
```

生产可用 MySQL，把 `DATABASE_URL` 换成 `mysql://用户:密码@主机:3306/news_summary`，并先执行 Java 侧的 `backend/src/main/resources/init.sql`（或已有库的迁移脚本 `docs/migrations/2026-12-unify-history.sql`）。SQLite 建表语句在 `migrations/sqlite.sql`。

前端开发时把 Vite 的 `API_TARGET` 指到本服务（例如 `http://localhost:8080`）。

环境变量：

| 变量 | 默认 | 说明 |
| --- | --- | --- |
| `DATABASE_URL` | `sqlite://data.db?mode=rwc` | sqlx Any：`mysql://` 或 `sqlite://` |
| `JWT_SECRET` | `change-me-in-production` | HS256 密钥，UTF-8 字节；务必更换 |
| `PORT` | `8080` | 监听端口（路由前缀 `/api`，与 Java `context-path` 一致） |
| `CORS_ORIGINS` | 本机 Vite 常用源 | 逗号分隔，且 `allowCredentials=true` |
| `TEXTRANK_PYTHON` | `python3` | 解释器 |
| `TEXTRANK_SCRIPT` | `../backend/algorithm/textrank_algorithm.py` | 算法脚本 |
| `TEXTRANK_TIMEOUT_SECS` | `30` | 子进程超时 |

```bash
cargo test
cargo clippy --all-targets -- -D warnings
cargo build --release
```

构建与测试记录见 [BUILD_LOG.md](BUILD_LOG.md)。

## 模块结构

```
rust/
  src/main.rs          入口
  src/lib.rs           组装与 tracing
  src/config.rs        环境变量
  src/auth.rs          JWT、白名单、管理员路径、鉴权中间件
  src/routes/          47 个与 Java Controller 对应的接口
  src/textrank.rs      子进程调用 Python `--stdin-json`
  src/util/url_safety.rs  抓取防 SSRF
  src/util/document.rs    txt / docx 解析（禁 DTD）
  src/fetch.rs         网址抓取（证书校验、手动重定向）
  migrations/sqlite.sql
  tests/               对照 Java 34 个用例的集成测试
```

## 与 Java 的接口对照

路由前缀均为 `/api`，响应 `{"code","message","data"}`，分页 `{records,total,size,current,pages}`（`pageSize` 上限 100）。行为以查漏补缺后的 Java 实现为准：

- 鉴权：只认 `Authorization: Bearer`；无效/无 `exp` → HTTP 401；回查用户（删除/禁用立即失效）；角色以数据库为准；管理路径非管理员 → HTTP 403。白名单：`/auth/login`、`/auth/register`、`/admin-apply/apply`、`/announcement/list`、OPTIONS。忽略 `X-User-Id`。
- 认证：`POST /auth/login|register`，`GET /auth/info`，`PUT /auth/password`；注册强制普通用户；登录失败统一「用户名或密码错误」，待审/被拒管理员申请有专门提示。
- 个人中心：`GET/PUT /user/profile`；公开公告 `GET /announcement/list`（仅 status=1）。
- 摘要：`POST /summary/generate`，`GET /summary/history|{id}`，删除与 `txt/json` 导出，`GET /summary/stats`；历史 `GET /history/page|{id}`、`PUT /history/score`、删除。同表 `t_summary_record`，越权 404，算法失败 body.code=502。
- 抓取：`POST /fetch/url`、`POST /fetch/file`。
- 管理：`/admin/users|records|announcements|stopwords`，`/admin-apply/*`，`/banned-word*`（`/check` 对登录用户开放），`/operation-log/*`。

Java 业务异常（`RuntimeException`）保持 HTTP 200、`code=500`；参数问题 `code=400`；鉴权才改 HTTP 状态。这是为了兼容现有前端，不是 Rust 的惯用做法。

## 已知差异与未完成项

- TextRank 仍是 Python 子进程，生成一条摘要的耗时主要由算法决定，Rust 重写不会加快这一步。
- 后台维护的停用词仍未传入算法（与修复后的 Java 相同）。
- 业务操作仍不写 `t_operation_log`（与 Java 相同）。
- 网页正文抽取是按 Java 的选择器思路重写的简化实现，极端页面的提取结果可能与 Jsoup 版不完全一致。
- sqlx 使用运行时查询（不用 `query!` 宏），因此 MySQL 与 SQLite 的 SQL 需自行保证兼容（时间戳由 Rust 生成，分页 `LIMIT ? OFFSET ?`）。
- 抓取存在与 Java 相同的 DNS 重绑定时间窗；验证码仍是前端装饰。
- 未在 MySQL 上做与本次 SQLite 测试对等的自动化回归（接口按双库兼容编写，MySQL 需自行准备库表后手工验证）。

请不要把 `.env`、密钥、`target/` 或模型文件提交进仓库。
