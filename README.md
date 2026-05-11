# 基于TextRank的新闻摘要自动生成系统

> News Summary Auto-Generation System based on Improved TextRank Algorithm

毕业设计项目 —— 基于改进TextRank图排序算法的中文新闻摘要自动生成系统，集成四维可视化分析与全链路可解释性。

## 技术栈

| 层级 | 技术 |
|------|------|
| 前端 | Vue 3 + Element Plus + ECharts + Vite |
| 后端 | Spring Boot 2.7 + MyBatis-Plus + JWT |
| 算法 | Python 3 + jieba + scikit-learn + NumPy |
| 数据库 | MySQL 8.0 |
| 通信 | Java ProcessBuilder + JSON 松耦合 |

## 核心特性

- **改进TextRank算法** — 引入位置权重增强策略（标题句×1.5 / 首段×1.3 / 末段×1.1），针对中文新闻倒金字塔结构优化
- **四维可视化分析** — 句子权重柱状图 + 相似度热力图 + 句子网络图 + 关键词词云，让摘要生成过程可解释
- **算法解耦架构** — Python算法模块独立部署，通过ProcessBuilder + JSON与Java后端通信，便于算法迭代
- **降级容错机制** — 算法异常时自动降级为首尾句提取，保证系统可用性
- **完整用户系统** — 注册/登录/JWT鉴权 + 历史记录管理 + 管理员后台

## 快速开始

### 环境要求

- JDK 11+ / Python 3.8+ / MySQL 8.0+ / Maven 3.6+ / Node.js 16+

### 1. 数据库初始化

```bash
mysql -u root -p < backend/src/main/resources/init.sql
```

默认账号：`admin` / `admin123`  ·  `test` / `user123`

### 2. 启动后端

```bash
cd backend
mvn clean package -DskipTests
java -jar target/news-summary-system-1.0.0.jar
# 服务运行在 http://localhost:8080/api
# API文档 http://localhost:8080/api/doc.html
```

### 3. 安装Python依赖

```bash
cd backend/algorithm
pip install -r requirements.txt
```

### 4. 启动前端

```bash
cd frontend
npm install && npm run dev
# 访问 http://localhost:5173
```

> 也可直接用浏览器打开 `pages/index.html`（纯HTML备用方案）

## 项目结构

```
├── frontend/                  # Vue 3 前端
│   └── src/
│       ├── views/             # 页面组件（Home/SummaryCore/HistoryRecords/Profile/Admin/...）
│       ├── router/            # Vue Router 路由配置
│       └── utils/             # Axios 请求封装
├── backend/                   # Spring Boot 后端
│   ├── src/main/java/com/summary/
│   │   ├── controller/        # RESTful API 控制器
│   │   ├── service/           # 业务接口与实现（SummaryService 为核心）
│   │   ├── mapper/            # MyBatis Mapper
│   │   ├── entity/            # 数据库实体
│   │   ├── dto/               # 请求/响应 DTO
│   │   ├── config/            # Security / CORS / JWT 配置
│   │   └── algorithm/         # Java-Python 桥梁（TextrankProcessor）
│   ├── src/main/resources/
│   │   ├── init.sql           # 数据库建表脚本
│   │   └── application.yml    # 主配置
│   └── algorithm/             # Python 算法模块 ⭐
│       ├── textrank_algorithm.py  # 改进TextRank核心实现
│       ├── evaluate_rouge.py      # ROUGE评估脚本
│       └── requirements.txt
├── pages/                     # 纯HTML备用前端（可直接打开）
├── defense.html               # 答辩演示PPT（9:16竖屏）
└── DEPLOY.md                  # 详细部署指南
```

## 核心API

| 方法 | 路径 | 说明 |
|------|------|------|
| POST | `/api/auth/login` | 用户登录 |
| POST | `/api/auth/register` | 用户注册 |
| POST | `/api/summary/generate` | 生成摘要（核心接口） |
| GET | `/api/summary/history` | 历史记录 |
| GET | `/api/summary/{id}` | 摘要详情（含可视化数据） |
| GET | `/api/admin/stopwords` | 停用词管理 |

### 生成摘要示例

```bash
curl -X POST http://localhost:8080/api/summary/generate \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{
    "title": "测试新闻",
    "text": "新闻正文内容...",
    "sentenceCount": 3,
    "similarityThreshold": 0.10,
    "dampingFactor": 0.85
  }'
```

## 算法参数

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `similarityThreshold` | 0.10 | 相似度阈值，控制图稀疏度 |
| `dampingFactor` | 0.85 | 阻尼系数（PageRank随机跳转概率） |
| `titleWeight` | 1.5 | 标题句/首句位置权重 |
| `firstParaWeight` | 1.3 | 第一段句子权重 |
| `lastParaWeight` | 1.1 | 最后一段句子权重 |
| `convergenceThreshold` | 0.0001 | 收敛阈值 |
| `maxIterations` | 100 | 最大迭代次数 |
| `sentenceCount` | 3 | 提取句子数 |

## 运行ROUGE评估

```bash
cd backend/algorithm
python evaluate_rouge.py --test        # 完整测试套件
python evaluate_rouge.py --compare     # 原始 vs 改进 TextRank 对比
python evaluate_rouge.py --performance  # 性能基准测试
```

## 四维可视化

| 图表 | 说明 |
|------|------|
| 📊 句子权重柱状图 | 展示每个句子的TextRank得分 + 位置权重，直观比较重要性 |
| 🔥 相似度热力图 | 句子间语义关联强度矩阵，颜色越深越相似 |
| 🕸️ 句子网络图 | 以图结构展示句子之间的连接关系 |
| ☁️ 关键词词云 | TF-IDF提取的核心关键词，自动过滤停用词 |

## 创新点

1. **位置权重增强策略** — 针对中文新闻倒金字塔结构，对标题、首段、末段赋予差异化权重
2. **全链路四维可视化** — 使黑盒算法透明化，每一计算步骤可追溯
3. **算法解耦架构** — Python独立部署，Java通过ProcessBuilder调用，便于算法独立迭代
4. **降级容错机制** — 算法异常时自动降级，确保系统可用性

## License

MIT
