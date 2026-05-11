import pymysql
conn = pymysql.connect(host='localhost',port=3306,user='root',password='root',database='news_summary',charset='utf8mb4')
c=conn.cursor()
c.execute('DESCRIBE t_banned_word')
with open('desc_bw.txt','w',encoding='utf-8') as f:
    for r in c.fetchall(): f.write(str(r)+'\n')
c.close();conn.close()
