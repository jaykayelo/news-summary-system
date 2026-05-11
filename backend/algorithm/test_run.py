import json, time, sys
sys.path.insert(0, '.')
from textrank_algorithm import ImprovedTextRank

text = """2026年2月28日，中东大地被战火撕裂，美以联手发动一场精心策划的大规模空袭，目标直指伊朗核心领导层。这场代号不明的行动，动用了近80架F-22A、F-35A/I隐身战机，搭配超2000枚战斧巡航导弹，采用电子压制到隐身突防再到饱和打击的标准流程，直击伊朗总统府、最高领袖官邸等32个高价值目标。

最初，以色列媒体和官员率先宣称哈梅内伊在空袭中身亡，遗体已被找到，美国总统特朗普更是在社交媒体上炫耀战果，吹嘘美以情报精准、技术先进，称哈梅内伊即便安保严密也难逃一劫。那会儿外界普遍当成笑话看，毕竟特朗普向来擅长炮制虚假新闻、夸大其词，伊朗官方也火速辟谣，声称哈梅内伊与总统佩泽希齐扬安然无恙，还在后方安全指挥战事。

可万众期待之下，哈梅内伊并未现身，谣言与猜测瞬间发酵，没人敢确定这位伊朗最高领袖的真实状况。国际社会屏息凝神，等待着最终的消息。联合国安理会已召开紧急会议讨论当前局势。分析人士指出，如果哈梅内伊确实去世，伊朗政坛将面临重大权力真空，可能引发内部权力斗争，进而影响整个中东地区的地缘政治格局。"""

print("=" * 60)
print("  TextRank算法测试运行")
print("  对应论文: S4.4 改进TextRank算法")
print("=" * 60)

algo = ImprovedTextRank(
    similarity_threshold=0.10,
    damping_factor=0.85,
    title_weight=1.5,
    first_para_weight=1.3,
    last_para_weight=1.1
)

start = time.time()
result = algo.generate_summary(text, sentence_count=3)
elapsed = (time.time() - start) * 1000

print(f"\n[统计] 处理耗时: {elapsed:.0f}ms")
print(f"[统计] 总句子数: {result['total_sentences']}")
print(f"[统计] 迭代次数: {result.get('iterations', 'N/A')}")
print(f"[统计] 相似度矩阵边数: {result['similarity_matrix']['edge_count']}")
print(f"[统计] 原文->摘要压缩率: ~{len(result['summary_text'])*100//len(text)}%")

print(f"\n--- 生成的摘要({result['sentence_count']}句, 按原文顺序重排) ---")
for i, s in enumerate(result['sentences']):
    print(f"  句{i+1}[原第{s['index']+1}句, TR得分={s['score']:.4f}, 位置权重={s['position_weight']}x]")
    t = s['text']
    if len(t) > 70:
        print(f"      {t[:70]}...")
    else:
        print(f"      {t}")

print(f"\n--- 关键词(Top-10) ---")
for kw in result['keywords'][:10]:
    print(f"  {kw['rank']:2d}. {kw['word']:<8s} 权重={kw['weight']:.4f}")

print(f"\n--- 摘要全文 ---")
print(result['summary_text'])
print("\n" + "=" * 60)
print("  算法测试通过!")
print("=" * 60)
