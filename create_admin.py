import pymysql

conn = pymysql.connect(host='localhost', port=3306, user='root', password='root',
                       database='news_summary', charset='utf8mb4')
cursor = conn.cursor()

# 插入管理员账号
sql = """INSERT INTO t_user (username, password, email, real_name, role, status, create_time)
         VALUES ('admin', 'admin123', 'admin@news.com', '系统管理员', 1, 1, NOW())"""
try:
    cursor.execute(sql)
    conn.commit()
    print(f'OK: 管理员账号创建成功! ID={cursor.lastrowid}')
except Exception as e:
    if 'Duplicate' in str(e):
        print('OK: 管理员账号已存在，跳过')
    else:
        print(f'ERR: {e}')
finally:
    cursor.close()
    conn.close()
