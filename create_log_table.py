import pymysql

conn = pymysql.connect(host='localhost', port=3306, user='root', password='root', database='news_summary', charset='utf8mb4')
cur = conn.cursor()

sql = """
CREATE TABLE IF NOT EXISTS t_operation_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '日志ID',
    operator_id BIGINT DEFAULT NULL COMMENT '操作人ID',
    operator_name VARCHAR(50) DEFAULT NULL COMMENT '操作人名称',
    action VARCHAR(30) NOT NULL COMMENT '操作类型',
    description VARCHAR(500) DEFAULT NULL COMMENT '操作描述',
    ip_address VARCHAR(50) DEFAULT NULL COMMENT 'IP地址',
    method VARCHAR(20) DEFAULT NULL COMMENT '请求方法',
    url VARCHAR(255) DEFAULT NULL COMMENT '请求URL',
    params TEXT DEFAULT NULL COMMENT '请求参数',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
    KEY idx_action (action),
    KEY idx_operator_id (operator_id),
    KEY idx_create_time (create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表'
"""

try:
    cur.execute(sql)
    conn.commit()
    result = "OK - t_operation_log created"
except Exception as e:
    result = f"ERROR: {e}"

with open('C:/Users/Lenovo/Desktop/毕设系统/新建文件夹/log_result.txt', 'w', encoding='utf-8') as f:
    f.write(result)

cur.close()
conn.close()
