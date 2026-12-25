-- SQLite schema translated from backend/src/main/resources/init.sql (and schema-h2.sql)

CREATE TABLE IF NOT EXISTS t_user (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    username        VARCHAR(50)  NOT NULL,
    password        VARCHAR(200) NOT NULL,
    real_name       VARCHAR(50),
    email           VARCHAR(100),
    nickname        VARCHAR(30),
    avatar_url      TEXT,
    phone           VARCHAR(20),
    role            INTEGER DEFAULT 0,
    status          INTEGER DEFAULT 0,
    create_time     TEXT,
    deleted         INTEGER DEFAULT 0,
    UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS t_summary_record (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id             INTEGER,
    title               VARCHAR(300),
    original_text       TEXT,
    original_length     INTEGER DEFAULT 0,
    summary_text        TEXT,
    summary_length      INTEGER DEFAULT 0,
    sentence_count      INTEGER DEFAULT 3,
    algorithm_params    TEXT,
    keywords            VARCHAR(500),
    process_time        INTEGER DEFAULT 0,
    compression_ratio   REAL DEFAULT 0,
    category            VARCHAR(50),
    score               INTEGER,
    result_json         TEXT,
    create_time         TEXT
);

CREATE INDEX IF NOT EXISTS idx_user_time ON t_summary_record (user_id, create_time);

CREATE TABLE IF NOT EXISTS t_stopword (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    word            VARCHAR(50) NOT NULL,
    pos             VARCHAR(20),
    source          INTEGER DEFAULT 0,
    status          INTEGER DEFAULT 0,
    create_time     TEXT,
    UNIQUE (word)
);

CREATE TABLE IF NOT EXISTS t_keyword (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    record_id       INTEGER NOT NULL,
    word            VARCHAR(100) NOT NULL,
    weight          REAL DEFAULT 0,
    rank_num        INTEGER DEFAULT 0,
    create_time     TEXT
);

CREATE TABLE IF NOT EXISTS t_announcement (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    title           VARCHAR(200) NOT NULL,
    content         TEXT NOT NULL,
    publisher_id    INTEGER,
    publisher_name  VARCHAR(100),
    status          INTEGER DEFAULT 0,
    create_time     TEXT
);

CREATE TABLE IF NOT EXISTS t_banned_word (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    word            VARCHAR(100) NOT NULL,
    create_time     TEXT,
    UNIQUE (word)
);

CREATE TABLE IF NOT EXISTS t_admin_apply (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    username        VARCHAR(50) NOT NULL,
    password        VARCHAR(200) NOT NULL,
    real_name       VARCHAR(50),
    email           VARCHAR(100) NOT NULL,
    reason          VARCHAR(500),
    status          INTEGER DEFAULT 0,
    reviewer_id     INTEGER,
    review_note     VARCHAR(300),
    apply_time      TEXT,
    review_time     TEXT,
    UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS t_operation_log (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    operator_id     INTEGER,
    operator_name   VARCHAR(50),
    action          VARCHAR(30) NOT NULL,
    description     VARCHAR(500),
    ip_address      VARCHAR(50),
    method          VARCHAR(20),
    url             VARCHAR(255),
    params          TEXT,
    create_time     TEXT
);
