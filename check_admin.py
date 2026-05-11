import pymysql

conn = pymysql.connect(host='localhost', port=3306, user='root', password='root',
                       database='news_summary', charset='utf8mb4')
cursor = conn.cursor()
cursor.execute("SELECT id, username, password, role FROM t_user WHERE username='admin'")
row = cursor.fetchone()
if row:
    print(f'ID={row[0]}, user={row[1]}, pwd={row[2]}, role={row[3]}')
else:
    print('admin not found!')
cursor.close()
conn.close()
