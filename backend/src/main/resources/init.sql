-- ============================================================
--  新闻摘要系统 - 数据库初始化脚本（与实体类完全匹配）
--  数据库: news_summary  字符集: utf8mb4
--  MySQL: 8.4
-- ============================================================

CREATE DATABASE IF NOT EXISTS news_summary DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
USE news_summary;

-- -----------------------------------------------------------
--  1. 用户表 t_user (匹配 User.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_user;
CREATE TABLE t_user (
    id              BIGINT          NOT NULL AUTO_INCREMENT COMMENT '用户ID',
    username        VARCHAR(50)     NOT NULL COMMENT '用户名',
    password        VARCHAR(200)    NOT NULL COMMENT '密码(BCrypt)',
    real_name       VARCHAR(50)     DEFAULT NULL COMMENT '真实姓名',
    email           VARCHAR(100)    DEFAULT NULL COMMENT '邮箱',
    role            INT             DEFAULT 0 COMMENT '角色:0=普通用户,1=管理员',
    status          INT             DEFAULT 0 COMMENT '状态:0=正常,1=禁用',
    create_time     DATETIME        DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    deleted         TINYINT         DEFAULT 0 COMMENT '逻辑删除:0=未删,1=已删',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- 测试数据
INSERT INTO t_user (username, password, real_name, email, role, status) VALUES
('test', '$2a$10$N.ZOn9G6/YLFixAOPMg9Z.vdHvUqkHVNSA3IYU0HoXbGEzCfPhmSs', 'TestUser', 'test@example.com', 0, 0);
INSERT INTO t_user (username, password, real_name, email, role, status) VALUES
('admin', '$2a$10$N.ZOn9G6/YLFixAOPMg9Z.vdHvUqkHVNSA3IYU0HoXbGEzCfPhmSs', 'Admin', 'admin@system.com', 1, 0);

-- -----------------------------------------------------------
--  2. 摘要记录表 t_summary_record (匹配 SummaryRecord.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_summary_record;
CREATE TABLE t_summary_record (
    id                  BIGINT      NOT NULL AUTO_INCREMENT COMMENT '记录ID',
    user_id             BIGINT      DEFAULT NULL COMMENT '用户ID',
    title               VARCHAR(300) DEFAULT NULL COMMENT '新闻标题',
    original_text       LONGTEXT    DEFAULT NULL COMMENT '原始新闻文本',
    original_length     INT         DEFAULT 0 COMMENT '原文字数',
    summary_text        TEXT        DEFAULT NULL COMMENT '摘要文本',
    summary_length      INT         DEFAULT 0 COMMENT '摘要字数',
    sentence_count      INT         DEFAULT 3 COMMENT '提取句子数',
    algorithm_params    TEXT        DEFAULT NULL COMMENT '算法参数JSON',
    keywords            VARCHAR(500)DEFAULT NULL COMMENT '关键词列表',
    process_time        BIGINT      DEFAULT 0 COMMENT '处理耗时(ms)',
    compression_ratio   DECIMAL(5,2) DEFAULT 0.00 COMMENT '压缩率',
    category            VARCHAR(50) DEFAULT NULL COMMENT '新闻类别',
    create_time         DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='摘要记录表';

-- -----------------------------------------------------------
--  3. 停用词表 t_stopword (匹配 Stopword.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_stopword;
CREATE TABLE t_stopword (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '停用词ID',
    word            VARCHAR(50) NOT NULL COMMENT '停用词内容',
    pos             VARCHAR(20) DEFAULT NULL COMMENT '词性标注',
    source          INT         DEFAULT 0 COMMENT '来源:0=系统默认,1=自定义',
    status          INT         DEFAULT 0 COMMENT '状态:0=启用,1=禁用',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_word (word)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='停用词表';

-- -----------------------------------------------------------
--  4. 关键词表 t_keyword (匹配 Keyword.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_keyword;
CREATE TABLE t_keyword (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '关键词ID',
    record_id       BIGINT      NOT NULL COMMENT '关联摘要记录ID',
    word            VARCHAR(100)NOT NULL COMMENT '关键词文本',
    weight          DOUBLE      DEFAULT 0.0 COMMENT 'TF-IDF权重值',
    rank_num        INT         DEFAULT 0 COMMENT '排名',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_record_id (record_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='关键词表';

-- -----------------------------------------------------------
--  5. 系统公告表 t_announcement (匹配 Announcement.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_announcement;
CREATE TABLE t_announcement (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '公告ID',
    title           VARCHAR(200)NOT NULL COMMENT '公告标题',
    content         TEXT        NOT NULL COMMENT '公告内容',
    publisher_id    BIGINT      DEFAULT NULL COMMENT '发布者ID',
    publisher_name  VARCHAR(100)DEFAULT NULL COMMENT '发布者名称',
    status          INT         DEFAULT 0 COMMENT '状态:0=草稿,1=已发布,2=已撤回',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统公告表';

INSERT INTO t_announcement (title, content, publisher_id, publisher_name, status) VALUES
('Welcome', 'System is ready.', 1, 'admin', 1);

-- -----------------------------------------------------------
--  6. 违禁词表 t_banned_word (匹配 BannedWord.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_banned_word;
CREATE TABLE t_banned_word (
    id              INT         NOT NULL AUTO_INCREMENT COMMENT 'ID',
    word            VARCHAR(100)NOT NULL COMMENT '违禁词内容',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_word (word)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='违禁词表';

-- -----------------------------------------------------------
--  7. 历史记录表 history (匹配 History.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS history;
CREATE TABLE history (
    id                  INT         NOT NULL AUTO_INCREMENT COMMENT 'ID',
    user_id             BIGINT      DEFAULT NULL COMMENT '用户ID',
    original_text       LONGTEXT    DEFAULT NULL COMMENT '原文',
    summary_text        TEXT        DEFAULT NULL COMMENT '摘要',
    compression_ratio   DECIMAL(5,2) DEFAULT 0.00 COMMENT '压缩比',
    create_time         DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
    category            VARCHAR(50) DEFAULT NULL COMMENT '新闻类别',
    score               INT         DEFAULT NULL COMMENT '评分(1-5星)',
    PRIMARY KEY (id),
    KEY idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='历史记录表';

-- -----------------------------------------------------------
--  8. 管理员注册申请表 t_admin_apply (匹配 AdminApply.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_admin_apply;
CREATE TABLE t_admin_apply (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '申请ID',
    username        VARCHAR(50) NOT NULL COMMENT '用户名',
    password        VARCHAR(200) NOT NULL COMMENT '密码(BCrypt加密)',
    real_name       VARCHAR(50) DEFAULT NULL COMMENT '真实姓名',
    email           VARCHAR(100) NOT NULL COMMENT '邮箱',
    reason          VARCHAR(500) DEFAULT NULL COMMENT '申请理由',
    status          TINYINT     DEFAULT 0 COMMENT '状态：0=待审核 1=已通过 2=已拒绝',
    reviewer_id     BIGINT      DEFAULT NULL COMMENT '审核人ID',
    review_note     VARCHAR(300) DEFAULT NULL COMMENT '审核备注',
    apply_time      DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '申请时间',
    review_time     DATETIME    DEFAULT NULL COMMENT '审核时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_status (status),
    KEY idx_apply_time (apply_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='管理员注册申请表';

-- -----------------------------------------------------------
--  9. 操作日志表 t_operation_log (匹配 OperationLog.java)
-- -----------------------------------------------------------
DROP TABLE IF EXISTS t_operation_log;
CREATE TABLE t_operation_log (
    id              BIGINT      NOT NULL AUTO_INCREMENT COMMENT '日志ID',
    operator_id     BIGINT      DEFAULT NULL COMMENT '操作人ID',
    operator_name   VARCHAR(50) DEFAULT NULL COMMENT '操作人名称',
    action          VARCHAR(30) NOT NULL COMMENT '操作类型',
    description     VARCHAR(500) DEFAULT NULL COMMENT '操作描述',
    ip_address      VARCHAR(50) DEFAULT NULL COMMENT 'IP地址',
    method          VARCHAR(20) DEFAULT NULL COMMENT '请求方法',
    url             VARCHAR(255) DEFAULT NULL COMMENT '请求URL',
    params          TEXT        DEFAULT NULL COMMENT '请求参数',
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    PRIMARY KEY (id),
    KEY idx_action (action),
    KEY idx_operator_id (operator_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表';
