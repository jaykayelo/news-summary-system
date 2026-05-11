# -*- coding: utf-8 -*-
import pymysql
from datetime import datetime

conn = pymysql.connect(host='localhost', port=3306, user='root', password='', database='news_summary', charset='utf8mb4')
cur = conn.cursor()

title = "📢 系统升级：中英文停用词库与违禁词库全面扩充"
content = """【2026-05-12 系统公告】

一、停用词库升级（728条 → 1018条，新增290条英文停用词）
• 新增英文高频功能词：be动词全形态、助动词、情态动词
• 新增新闻套话词汇：said/reported/announced/according等
• 新增时间/数量/程度副词：monday/today/very/quite/always等
• 新增连接/过渡词：however/therefore/moreover/nonetheless等
• 效果：英文摘要关键词提取更精准，过滤无意义填充词

二、违禁词库升级（22条 → 53条，新增31条英文违禁词）
• 极端组织：ISIS/Taliban/Al-Qaeda/Boko Haram
• 色情内容：porn/pornography/nude/nsfw/onlyfans等
• 毒品类：cocaine/heroin/meth/fentanyl/opioid等
• 非法武器：AK-47/assault rifle/IED等
• 所有新增词汇均经过筛选，不影响正常新闻报道的摘要生成

三、算法优化同步上线
• 英文摘要长度惩罚机制：超长句不再被整段选入摘要
• 智能压缩比控制：摘要长度控制在原文35%以内
• 英文分句增强：超长段落自动二次拆分
• China Daily 等10个英文新闻站点爬取支持

感谢您的使用！如有问题请及时反馈。"""

sql = """INSERT INTO t_announcement (title, content, publisher_name, status, create_time)
VALUES (%s, %s, %s, %s, %s)"""
cur.execute(sql, (title, content, '系统管理员', 1, datetime.now().strftime('%Y-%m-%d %H:%M:%S')))
conn.commit()
print("公告发布成功！ID:", cur.lastrowid)
conn.close()
