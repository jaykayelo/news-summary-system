-- ============================================================
--  已有数据库升级脚本（2026-12 查漏补缺）
--  1. t_user 增加个人中心字段
--  2. t_summary_record 增加评分与算法完整输出
--  3. 旧 history 表的评分合并进 t_summary_record 后删除
--  执行前请先备份：mysqldump news_summary > backup.sql
-- ============================================================
USE news_summary;

ALTER TABLE t_user
    ADD COLUMN nickname   VARCHAR(30) DEFAULT NULL COMMENT '昵称'      AFTER email,
    ADD COLUMN avatar_url MEDIUMTEXT  DEFAULT NULL COMMENT '头像'      AFTER nickname,
    ADD COLUMN phone      VARCHAR(20) DEFAULT NULL COMMENT '手机号'    AFTER avatar_url;

ALTER TABLE t_summary_record
    ADD COLUMN score       INT      DEFAULT NULL COMMENT '用户评分1-5' AFTER category,
    ADD COLUMN result_json LONGTEXT DEFAULT NULL COMMENT '算法完整输出JSON' AFTER score,
    ADD KEY idx_user_time (user_id, create_time);

-- 旧版每次生成会同时写两张表，按 用户 + 原文 + 摘要 匹配，把 history 上的评分搬过来
UPDATE t_summary_record r
JOIN history h
  ON h.user_id = r.user_id
 AND h.original_text = r.original_text
 AND h.summary_text = r.summary_text
SET r.score = h.score
WHERE h.score IS NOT NULL AND r.score IS NULL;

-- 只有 history 里有、t_summary_record 里没有的记录（旧版写库失败时会出现）补进来
INSERT INTO t_summary_record (user_id, title, original_text, original_length, summary_text, summary_length,
                              compression_ratio, category, score, create_time)
SELECT h.user_id, LEFT(h.original_text, 30), h.original_text, CHAR_LENGTH(h.original_text),
       h.summary_text, CHAR_LENGTH(h.summary_text), h.compression_ratio, h.category, h.score, h.create_time
FROM history h
LEFT JOIN t_summary_record r
  ON r.user_id = h.user_id AND r.original_text = h.original_text AND r.summary_text = h.summary_text
WHERE r.id IS NULL;

-- 确认无误后再删除旧表
-- DROP TABLE history;
