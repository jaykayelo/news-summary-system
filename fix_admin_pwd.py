import pymysql
import bcrypt

# 生成 admin123 的 BCrypt 哈希
pwd = b'admin123'
hashed = bcrypt.hashpw(pwd, bcrypt.gensalt()).decode('utf-8')
print(f'Generated hash: {hashed}')

conn = pymysql.connect(host='localhost', port=3306, user='root', password='root',
                       database='news_summary', charset='utf8mb4')
cursor = conn.cursor()
cursor.execute("UPDATE t_user SET password=%s WHERE username='admin'", (hashed,))
conn.commit()
print(f'Updated: {cursor.rowcount} row(s)')
cursor.close()
conn.close()
