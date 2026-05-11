import pymysql

conn = pymysql.connect(host='localhost', port=3306, user='root', password='root',
                       database='news_summary', charset='utf8mb4')
cursor = conn.cursor()
cursor.execute("SELECT id, username, password, role, status FROM t_user")
for row in cursor.fetchall():
    print(f'ID={row[0]}, user={row[1]}, pwd={row[2][:20]}..., role={row[3]}, status={row[4]}')
cursor.close()
conn.close()
