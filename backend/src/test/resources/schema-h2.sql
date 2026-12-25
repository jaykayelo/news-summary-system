-- 由 src/main/resources/init.sql 转换的 H2（MySQL 模式）测试表结构；改表时请同步

DROP TABLE IF EXISTS t_user;
CREATE TABLE t_user (
    id              BIGINT          NOT NULL AUTO_INCREMENT,
    username        VARCHAR(50)     NOT NULL,
    password        VARCHAR(200)    NOT NULL,
    real_name       VARCHAR(50)     DEFAULT NULL,
    email           VARCHAR(100)    DEFAULT NULL,
    nickname        VARCHAR(30)     DEFAULT NULL,
    avatar_url      MEDIUMTEXT      DEFAULT NULL,
    phone           VARCHAR(20)     DEFAULT NULL,
    role            INT             DEFAULT 0,
    status          INT             DEFAULT 0,
    create_time     DATETIME        DEFAULT CURRENT_TIMESTAMP,
    deleted         TINYINT         DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT uk_username_t_user UNIQUE (username)
);

DROP TABLE IF EXISTS t_summary_record;
CREATE TABLE t_summary_record (
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    user_id             BIGINT      DEFAULT NULL,
    title               VARCHAR(300) DEFAULT NULL,
    original_text       LONGTEXT    DEFAULT NULL,
    original_length     INT         DEFAULT 0,
    summary_text        TEXT        DEFAULT NULL,
    summary_length      INT         DEFAULT 0,
    sentence_count      INT         DEFAULT 3,
    algorithm_params    TEXT        DEFAULT NULL,
    keywords            VARCHAR(500) DEFAULT NULL,
    process_time        BIGINT      DEFAULT 0,
    compression_ratio   DECIMAL(5,2) DEFAULT 0.00,
    category            VARCHAR(50) DEFAULT NULL,
    score               INT         DEFAULT NULL,
    result_json         LONGTEXT    DEFAULT NULL,
    create_time         DATETIME    DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

DROP TABLE IF EXISTS t_stopword;
CREATE TABLE t_stopword (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    word            VARCHAR(50) NOT NULL,
    pos             VARCHAR(20) DEFAULT NULL,
    source          INT         DEFAULT 0,
    status          INT         DEFAULT 0,
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_word_t_stopword UNIQUE (word)
);

DROP TABLE IF EXISTS t_keyword;
CREATE TABLE t_keyword (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    record_id       BIGINT      NOT NULL,
    word            VARCHAR(100) NOT NULL,
    weight          DOUBLE      DEFAULT 0.0,
    rank_num        INT         DEFAULT 0,
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

DROP TABLE IF EXISTS t_announcement;
CREATE TABLE t_announcement (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    title           VARCHAR(200) NOT NULL,
    content         TEXT        NOT NULL,
    publisher_id    BIGINT      DEFAULT NULL,
    publisher_name  VARCHAR(100) DEFAULT NULL,
    status          INT         DEFAULT 0,
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);

DROP TABLE IF EXISTS t_banned_word;
CREATE TABLE t_banned_word (
    id              INT         NOT NULL AUTO_INCREMENT,
    word            VARCHAR(100) NOT NULL,
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    CONSTRAINT uk_word_t_banned_word UNIQUE (word)
);

DROP TABLE IF EXISTS t_admin_apply;
CREATE TABLE t_admin_apply (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    username        VARCHAR(50) NOT NULL,
    password        VARCHAR(200) NOT NULL,
    real_name       VARCHAR(50) DEFAULT NULL,
    email           VARCHAR(100) NOT NULL,
    reason          VARCHAR(500) DEFAULT NULL,
    status          TINYINT     DEFAULT 0,
    reviewer_id     BIGINT      DEFAULT NULL,
    review_note     VARCHAR(300) DEFAULT NULL,
    apply_time      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    review_time     DATETIME    DEFAULT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_username_t_admin_apply UNIQUE (username)
);

DROP TABLE IF EXISTS t_operation_log;
CREATE TABLE t_operation_log (
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    operator_id     BIGINT      DEFAULT NULL,
    operator_name   VARCHAR(50) DEFAULT NULL,
    action          VARCHAR(30) NOT NULL,
    description     VARCHAR(500) DEFAULT NULL,
    ip_address      VARCHAR(50) DEFAULT NULL,
    method          VARCHAR(20) DEFAULT NULL,
    url             VARCHAR(255) DEFAULT NULL,
    params          TEXT        DEFAULT NULL,
    create_time     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id)
);
