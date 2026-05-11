import pymysql

conn = pymysql.connect(host='localhost', port=3306, user='root', password='root',
                       database='news_summary', charset='utf8mb4')
cursor = conn.cursor()

# 加上 category 和 status 列
try:
    cursor.execute("ALTER TABLE t_banned_word ADD COLUMN category VARCHAR(50) DEFAULT '其他' AFTER word")
    print('added category')
except: pass
try:
    cursor.execute("ALTER TABLE t_banned_word ADD COLUMN status TINYINT(1) DEFAULT 1 AFTER category")
    print('added status')
except: pass
conn.commit()

# 清空重填
cursor.execute("TRUNCATE TABLE t_banned_word")

banned_words = [
    ("法轮功", "政治敏感"), ("六四事件", "政治敏感"), ("八九风波", "政治敏感"),
    ("天安门屠杀", "政治敏感"), ("江泽民下台", "政治敏感"), ("习近平下台", "政治敏感"),
    ("推翻中共", "政治敏感"), ("台独", "政治敏感"), ("藏独", "政治敏感"),
    ("疆独", "政治敏感"), ("港独", "政治敏感"), ("分裂国家", "政治敏感"),
    ("颠覆政权", "政治敏感"), ("暴力革命", "政治敏感"), ("颜色革命", "政治敏感"),
    ("非法集会", "政治敏感"), ("反党反社会主义", "政治敏感"),
    ("攻击党和国家领导人", "政治敏感"), ("诋毁国家制度", "政治敏感"),
    ("恐怖袭击", "暴力恐怖"), ("炸弹爆炸", "暴力恐怖"), ("杀人放火", "暴力恐怖"),
    ("绑架勒索", "暴力恐怖"), ("持刀抢劫", "暴力恐怖"), ("黑社会", "暴力恐怖"),
    ("帮派斗殴", "暴力恐怖"), ("贩毒吸毒", "违法犯罪"), ("制毒", "违法犯罪"),
    ("走私武器", "违法犯罪"), ("人体炸弹", "暴力恐怖"), ("自杀式袭击", "暴力恐怖"),
    ("枪击案", "暴力恐怖"), ("连环杀人", "暴力恐怖"), ("碎尸", "暴力恐怖"),
    ("色情服务", "色情低俗"), ("卖淫嫖娼", "色情低俗"), ("裸聊", "色情低俗"),
    ("一夜情", "色情低俗"), ("换妻", "色情低俗"), ("淫秽物品", "色情低俗"),
    ("黄色网站", "色情低俗"), ("成人视频", "色情低俗"), ("脱衣舞", "色情低俗"),
    ("性交易", "色情低俗"), ("援交", "色情低俗"), ("约炮", "色情低俗"),
    ("网络赌博", "赌博诈骗"), ("地下钱庄", "赌博诈骗"), ("电信诈骗", "赌博诈骗"),
    ("传销组织", "赌博诈骗"), ("非法集资", "赌博诈骗"), ("庞氏骗局", "赌博诈骗"),
    ("洗钱", "赌博诈骗"), ("高利贷", "赌博诈骗"), ("套路贷", "赌博诈骗"),
    ("杀猪盘", "赌博诈骗"), ("网络诈骗", "赌博诈骗"),
    ("假币制造", "其他违规"), ("发票造假", "其他违规"), ("考试作弊", "其他违规"),
    ("学术造假", "其他违规"), ("抄袭剽窃", "其他违规"), ("侵犯隐私", "其他违规"),
    ("人肉搜索", "其他违规"), ("网络暴力", "其他违规"), ("恶意造谣", "其他违规"),
    ("传播谣言", "其他违规"), ("虚假广告", "其他违规"), ("假冒伪劣", "其他违规"),
    ("侵权盗版", "其他违规"), ("非法经营", "其他违规"), ("逃税漏税", "其他违规"),
]

for i, (word, cat) in enumerate(banned_words, 1):
    cursor.execute(
        "INSERT INTO t_banned_word (id, word, category, status, create_time) VALUES (%s,%s,%s,%s,NOW())",
        (i, word, cat, 1)
    )

conn.commit()
print(f'banned words: {len(banned_words)} OK')
cursor.close()
conn.close()
