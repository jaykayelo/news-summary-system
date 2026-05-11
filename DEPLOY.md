# 新闻摘要系统 - 部署指南

> 基于改进TextRank算法的新闻摘要自动生成系统  
> 对应论文：第3章 系统设计、第5章 系统实现、第6章 实验评估

---

## 一、环境要求

| 组件 | 版本要求 | 说明 |
|------|---------|------|
| **JDK** | 11+ (推荐17) | Spring Boot 2.7 运行环境 |
| **Python** | 3.8+ (推荐3.10) | TextRank算法模块 |
| **MySQL** | 8.0+ | 数据存储（utf8mb4字符集） |
| **Maven** | 3.6+ | Java项目构建工具 |
| **Node.js** | 16+ (推荐18) | Vue 3前端构建（可选，前端为纯HTML时不需要） |

---

## 二、快速开始（5分钟启动）

### Step 1: 安装数据库

```bash
# 登录MySQL
mysql -u root -p

# 执行初始化脚本（创建数据库、表结构、初始数据）
source backend/src/main/resources/init.sql

# 验证表是否创建成功
USE news_summary;
SHOW TABLES;
```

**默认测试账号：**
| 账号 | 密码 | 角色 |
|------|------|------|
| `admin` | `admin123` | 管理员 |
| `test` | `user123` | 普通用户 |

> ⚠️ 首次登录后请修改默认密码！

---

### Step 2: 配置后端

```bash
cd backend

# 修改数据库连接配置（如密码不同）
# 编辑 src/main/resources/application.yml
#   spring.datasource.password: 你的MySQL密码

# 构建项目（跳过测试）
mvn clean package -DskipTests

# 启动后端服务
java -jar target/news-summary-system-1.0.0.jar
```

启动成功标志：
```
========================================
  新闻摘要系统启动成功！
  地址: http://localhost:8080/api
  API文档: http://localhost:8080/api/doc.html
========================================
```

---

### Step 3: 安装Python依赖

```bash
cd backend/algorithm

# 创建虚拟环境（推荐）
python -m venv venv

# 激活虚拟环境
# Windows:
venv\Scripts\activate
# Linux/Mac:
source venv/bin/activate

# 安装依赖
pip install -r requirements.txt

# 验证安装
python textrank_algorithm.py --help
```

---

### Step 4: 启动前端

**方式A：直接打开HTML文件（推荐用于答辩演示）**
```
直接用浏览器打开 pages/index.html
```

**方式B：使用本地HTTP服务器（避免跨域问题）**
```bash
# 使用Python内置服务器
cd pages
python -m http.server 3000

# 浏览器访问: http://localhost:3000/index.html
```

**方式C：Vue CLI开发服务器**
```bash
npm install
npm run dev
# 访问: http://localhost:5173
```

---

## 三、启动顺序总结

```
1. MySQL (端口3306)
      ↓
2. Spring Boot后端 (端口8080)
      ↓
3. Python算法模块 (被Java调用，无需单独启动)
      ↓
4. 前端页面 (端口3000 或直接打开HTML)
```

---

## 四、接口文档

启动后端后访问 **http://localhost:8080/api/doc.html** 查看完整API文档。

### 核心接口速查

| 方法 | 路径 | 说明 | 认证 |
|------|------|------|------|
| POST | `/api/auth/login` | 用户登录 | ❌ |
| POST | `/api/auth/register` | 用户注册 | ❌ |
| POST | `/api/summary/generate` | **生成摘要** | ✅ JWT |
| GET | `/api/summary/history` | 历史记录 | ✅ JWT |
| GET | `/api/summary/{id}` | 摘要详情 | ✅ JWT |
| GET | `/api/summary/{id}/export/txt` | 导出TXT | ✅ JWT |
| GET | `/api/summary/{id}/export/json` | 导出JSON | ✅ JWT |
| GET | `/api/admin/stopwords` | 停用词列表 | ✅ Admin |
| GET | `/api/admin/records/stats` | 系统统计 | ✅ Admin |

### 核心请求示例：生成摘要

```bash
curl -X POST http://localhost:8080/api/summary/generate \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <your-token>" \
  -d '{
    "title": "测试新闻",
    "text": "这里是新闻文本内容...",
    "sentenceCount": 3,
    "similarityThreshold": 0.10,
    "dampingFactor": 0.85
  }'
```

响应示例：
```json
{
  "code": 200,
  "message": "操作成功",
  "data": {
    "recordId": 1,
    "summaryText": "生成的摘要文本...",
    "sentences": [...],
    "keywords": [...],
    "similarityMatrix": {...},
    "processTime": 1250,
    "stats": {...}
  }
}
```

---

## 五、算法参数说明（对应论文§4.4节）

| 参数 | 默认值 | 论文出处 | 说明 |
|------|--------|---------|------|
| `similarityThreshold` | 0.10 | §4.4.2 | 相似度阈值θ，控制图稀疏度 |
| `dampingFactor` | 0.85 | §4.4.4 | 阻尼系数d，PageRank随机跳转概率 |
| `titleWeight` | 1.5 | §4.4.1 | 标题句/首句位置权重 |
| `firstParaWeight` | 1.3 | §4.4.1 | 第一段句子权重 |
| `lastParaWeight` | 1.1 | §4.4.1 | 最后一段句子权重 |
| `convergenceThreshold` | 0.0001 | §4.4.4 | 收敛阈值ε |
| `maxIterations` | 100 | §4.4.4 | 最大迭代次数 |
| `sentenceCount` | 3 | §6.3.3 | 提取句子数(2/3/5) |

---

## 六、运行ROUGE评估实验

```bash
cd backend/algorithm

# 运行完整测试套件（ROUGE + 对比 + 性能 + 并发）
python evaluate_rouge.py --test

# 仅运行对比实验（原始TextRank vs 改进TextRank）
python evaluate_rouge.py --compare

# 仅运行性能基准测试
python evaluate_rouge.py --performance

# 并发测试（模拟10个并发用户）
python evaluate_rouge.py --concurrent 10
```

---

## 七、常见问题排查

### Q1: 后端启动报"数据库连接失败"
- 检查MySQL是否启动：`mysql -u root -p`
- 确认数据库已创建：`SHOW DATABASES LIKE 'news_summary'`
- 检查application.yml中的数据库账号密码

### Q2: Python算法模块报错"No module named jieba"
```bash
pip install jieba scikit-learn numpy
```

### Q3: 前端页面空白或API请求失败
- 确认后端已启动（访问 http://localhost:8080/api/doc.html）
- 检查浏览器控制台是否有CORS错误
- 如果直接打开HTML文件，需确保后端允许跨域（已配置）

### Q4: 摘要生成返回降级结果
- 检查Python环境是否正确安装依赖
- 查看后端日志中的 `[TextRank]` 开头的日志信息
- 确认textrank_algorithm.py路径正确

### Q5: Maven构建失败
- 确认JDK版本 >= 11：`java -version`
- 尝试清理后重新构建：`mvn clean package -DskipTests -U`

---

## 八、项目目录结构

```
新建文件夹/
├── 论文.docx                          # 毕业论文
├── pages/                             # 前端页面（Vue 3纯HTML）
│   ├── index.html                     # 首页/新闻输入
│   ├── login.html / register.html     # 登录注册
│   ├── result.html                    # 结果展示（ECharts可视化）
│   ├── history.html                   # 历史记录
│   ├── preprocess.html                # 预处理展示
│   ├── evaluate.html                  # ROUGE评估展示
│   └── admin_*.html                   # 管理后台（6个页面）
│
└── backend/                           # Spring Boot后端
    ├── pom.xml                        # Maven配置
    │
    └── src/main/
        ├── java/com/summary/
        │   ├── NewsSummaryApplication.java     # 启动类
        │   │
        │   ├── config/                         # 配置层
        │   │   ├── SecurityConfig.java         # Spring Security
        │   │   ├── WebMvcConfig.java           # CORS + 拦截器注册
        │   │   ├── JwtInterceptor.java         # JWT认证拦截器
        │   │   ├── Knife4jConfig.java          # API文档配置
        │   │   └── MyMetaObjectHandler.java    # 自动填充
        │   │
        │   ├── controller/                     # 控制器层（RESTful API）
        │   │   ├── AuthController.java         # /api/auth/*
        │   │   ├── SummaryController.java       # /api/summary/* （核心）
        │   │   ├── AdminUserController.java    # /api/admin/users
        │   │   ├── AdminRecordsController.java # /api/admin/records
        │   │   ├── AdminStopwordController.java# /api/admin/stopwords
        │   │   └── AdminAnnouncementController.java
        │   │
        │   ├── service/                        # 服务接口层
        │   │   ├── UserService.java
        │   │   ├── SummaryService.java         # 核心业务接口
        │   │   ├── StopwordService.java
        │   │   └── AnnouncementService.java
        │   │
        │   ├── service/impl/                   # 服务实现层
        │   │   ├── UserServiceImpl.java
        │   │   ├── SummaryServiceImpl.java     # 摘要生成核心逻辑
        │   │   ├── StopwordServiceImpl.java
        │   │   └── AnnouncementServiceImpl.java
        │   │
        │   ├── mapper/                         # MyBatis Mapper接口
        │   │   ├── UserMapper.java             # → t_user
        │   │   ├── SummaryRecordMapper.java    # → t_summary_record
        │   │   ├── StopwordMapper.java         # → t_stopword
        │   │   ├── KeywordMapper.java          # → t_keyword
        │   │   └── AnnouncementMapper.java     # → t_announcement
        │   │
        │   ├── entity/                         # JPA实体类（对应数据库表）
        │   │   ├── User.java                   # 表4-1
        │   │   ├── SummaryRecord.java          # 表4-2
        │   │   ├── Stopword.java               # 表4-3
        │   │   ├── Keyword.java                # 表4-4
        │   │   └── Announcement.java           # 表4-5
        │   │
        │   ├── dto/                            # 数据传输对象
        │   │   ├── LoginRequest.java
        │   │   ├── SummaryRequest.java         # 摘要生成请求
        │   │   ├── SummaryResponse.java        # 摘要生成响应（含可视化数据）
        │   │   └── PageRequest.java            # 分页请求
        │   │
        │   ├── common/                         # 公共组件
        │   │   ├── Result.java                 # 统一响应封装
        │   │   ├── JwtUtil.java                # JWT工具类
        │   │   └── GlobalExceptionHandler.java # 全局异常处理
        │   │
        │   └── algorithm/                      # 算法模块（Java-Python桥梁）
        │       └── TextrankProcessor.java      # 调用Python脚本
        │
        ├── main/resources/
        │   ├── application.yml                 # 主配置文件
        │   └── init.sql                        # 数据库建表脚本
        │
        └── algorithm/                          # Python算法模块 ⭐核心
            ├── textrank_algorithm.py            # 改进TextRank算法实现
            ├── evaluate_rouge.py              # ROUGE评估脚本
            └── requirements.txt               # Python依赖
```

---

## 九、答辩演示建议

### 推荐演示流程（约8分钟）

1. **登录系统** (30s) — 展示登录页和JWT鉴权流程
2. **输入新闻文本** (1min) — 展示示例加载、字数统计、参数设置面板
3. **生成摘要** (1min) — 展示6步进度动画（对应论文§4.4.6流程图）
4. **结果展示** (2min) — 重点展示：
   - 原文 vs 摘要对照（三栏布局）
   - **相似度热力图**（ECharts，论文创新点）
   - **关键词云**（论文创新点）
   - 句子权重柱状图
   - 关键词点击高亮原文
5. **历史记录** (30s) — 分页查询、搜索、导出功能
6. **管理后台** (1min) — 停用词管理、用户管理、数据统计
7. **ROUGE评估** (1min) — 展示评估指标和对比数据
8. **预处理展示** (30s) — 分词结果、TF-IDF矩阵可视化

### 可能的提问准备

| 问题 | 回答要点 |
|------|---------|
| 为什么选择TextRank？ | 无监督方法，无需标注语料；基于图的排序算法适合中文新闻场景 |
| 位置权重的依据？ | 新闻倒金字塔结构：首段含核心信息，末段含结论 |
| TF-IDF的作用？ | 将句子映射到向量空间，计算语义相似度，比共现更准确 |
| 阈值θ=0.1怎么确定的？ | 实验调优：过小噪声大，过大图稀疏丢失信息 |
| 系统能处理多长文本？ | 支持50-10000字，单篇<3秒（论文§6.3.1） |
| 如何保证一致性？ | 摘要按原文顺序重排（非按权重排序），保持语义连贯 |
