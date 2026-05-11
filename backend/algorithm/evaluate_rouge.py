#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
ROUGE评估脚本 - 论文§6.3.2 实验评估

功能：
  1. 计算ROUGE-1/2/L指标
  2. 对比原始TextRank vs 改进TextRank
  3. 不同长度文本的性能测试
  4. 并发性能测试

使用方式：
  python evaluate_rouge.py --test                    # 运行完整测试套件
  python evaluate_rouge.py --rouge ref.txt hyp.txt    # 计算单组ROUGE
  python evaluate_rouge.py --compare                 # 对比实验
  python evaluate_rouge.py --performance             # 性能基准测试
"""

import argparse
import json
import os
import re
import sys
import time
import threading
from collections import Counter

# ============================================================
# 尝试导入rouge库，如果没有则使用内置实现
# ============================================================
try:
    from rouge import Rouge
    HAS_ROUGE_LIB = True
except ImportError:
    HAS_ROUGE_LIB = False

try:
    import numpy as np
    HAS_NUMPY = True
except ImportError:
    HAS_NUMPY = False


# ============================================================
# 内置ROUGE实现（当rouge库不可用时使用）
# ============================================================
class SimpleRouge:
    """
    简化版ROUGE计算器
    
    支持指标：
      - ROUGE-1: 一元语法重叠（词级别）
      - ROUGE-2: 二元语法重叠（相邻词对）
      - ROUGE-L: 最长公共子序列
    """

    @staticmethod
    def tokenize(text):
        """中文分词（简单按字符+常用词切分）"""
        # 去除标点
        text = re.sub(r'[^\u4e00-\u9fa5a-zA-Z0-9]', '', text)
        return list(text)

    @staticmethod
    def get_ngrams(tokens, n):
        """获取n-gram"""
        return [tuple(tokens[i:i+n]) for i in range(len(tokens)-n+1)]

    @staticmethod
    def lcs_length(x, y):
        """最长公共子序列长度"""
        m, n = len(x), len(y)
        if m == 0 or n == 0:
            return 0
        dp = [[0]*(n+1) for _ in range(m+1)]
        for i in range(1, m+1):
            for j in range(1, n+1):
                if x[i-1] == y[j-1]:
                    dp[i][j] = dp[i-1][j-1] + 1
                else:
                    dp[i][j] = max(dp[i-1][j], dp[i][j-1])
        return dp[m][n]

    @classmethod
    def rouge_n(cls, reference, hypothesis, n=1):
        """
        计算ROUGE-N得分
        
        Args:
            reference: 参考摘要（人工标注）
            hypothesis: 系统生成摘要
            n: n-gram阶数
            
        Returns:
            precision, recall, f1
        """
        ref_tokens = cls.tokenize(reference)
        hyp_tokens = cls.tokenize(hypothesis)
        
        ref_ngrams = Counter(cls.get_ngrams(ref_tokens, n))
        hyp_ngrams = Counter(cls.get_ngrams(hyp_tokens, n))
        
        if not hyp_ngrams:
            return 0.0, 0.0, 0.0
        
        overlap = sum((hyp_ngrams & ref_ngrams).values())
        
        precision = overlap / len(hyp_ngrams) if hyp_ngrams else 0
        recall = overlap / len(ref_ngrams) if ref_ngrams else 0
        f1 = 2*precision*recall/(precision+recall) if (precision+recall) > 0 else 0
        
        return precision, recall, f1

    @classmethod
    def rouge_l(cls, reference, hypothesis):
        """
        计算ROUGE-L得分（基于最长公共子序列）
        """
        ref_tokens = cls.tokenize(reference)
        hyp_tokens = cls.tokenize(hypothesis)
        
        lcs_len = cls.lcs_length(ref_tokens, hyp_tokens)
        
        if not ref_tokens or not hyp_tokens:
            return 0.0, 0.0, 0.0
        
        precision = lcs_len / len(hyp_tokens)
        recall = lcs_len / len(ref_tokens)
        f1 = 2*precision*recall/(precision+recall) if (precision+recall) > 0 else 0
        
        return precision, recall, f1

    @classmethod
    def compute_all(cls, reference, hypothesis):
        """计算全部ROUGE指标"""
        r1_p, r1_r, r1_f = cls.rouge_n(reference, hypothesis, 1)
        r2_p, r2_r, r2_f = cls.rouge_n(reference, hypothesis, 2)
        rl_p, rl_r, rl_f = cls.rouge_l(reference, hypothesis)
        
        return {
            'rouge-1': {'precision': round(r1_p, 4), 'recall': round(r1_r, 4), 'f1': round(r1_f, 4)},
            'rouge-2': {'precision': round(r2_p, 4), 'recall': round(r2_r, 4), 'f1': round(r2_f, 4)},
            'rouge-l': {'precision': round(rl_p, 4), 'recall': round(rl_r, 4), 'f1': round(rl_f, 4)},
        }


# ============================================================
# 测试数据集（对应论文§6.3节实验数据）
# ============================================================
TEST_ARTICLES = [
    {
        'title': '美伊冲突新闻报道',
        'text': '''2026年2月28日，中东大地被战火撕裂，美以联手发动一场精心策划的大规模空袭，目标直指伊朗核心领导层。这场代号不明的行动，动用了近80架F-22A、F-35A/I隐身战机，搭配超2000枚战斧巡航导弹，采用"电子压制→隐身突防→饱和打击"的标准流程，直击伊朗总统府、最高领袖官邸等32个高价值目标，上演了一场教科书式的现代联合作战。

最初，以色列媒体和官员率先宣称哈梅内伊在空袭中身亡，遗体已被找到，美国总统特朗普更是在社交媒体上炫耀战果，吹嘘美以情报精准、技术先进，称哈梅内伊即便安保严密也难逃一劫。那会儿外界普遍当成笑话看，毕竟特朗普向来擅长炮制虚假新闻、夸大其词，伊朗官方也火速辟谣，声称哈梅内伊与总统佩泽希齐扬安然无恙，还在后方安全指挥战事。

可万众期待之下，哈梅内伊并未现身，谣言与猜测瞬间发酵，没人敢确定这位伊朗最高领袖的真实状况。国际社会屏息凝神，等待着最终的消息。联合国安理会已召开紧急会议讨论当前局势。分析人士指出，如果哈梅内伊确实去世，伊朗政坛将面临重大权力真空，可能引发内部权力斗争，进而影响整个中东地区的地缘政治格局。''',
        'reference_summary': '''2026年2月28日，美以联手发动大规模空袭，目标直指伊朗核心领导层。以色列媒体宣称哈梅内伊在空袭中身亡，但伊朗官方火速辟谣。哈梅内伊并未现身，国际社会屏息凝神等待消息。分析人士指出若哈梅内伊去世将引发伊朗政坛权力真空，影响中东地缘政治格局。'''
    },
    {
        'title': '人工智能技术发展',
        'text': '''近年来，人工智能技术取得了突破性进展。以ChatGPT为代表的大语言模型展现出惊人的语言理解和生成能力，在自然语言处理、代码生成、创意写作等领域表现优异。与此同时，计算机视觉技术也在不断进步，从图像分类到目标检测，再到图像生成，AI的能力边界正在快速扩展。

然而，人工智能技术的发展也带来了诸多挑战。数据隐私问题日益突出，训练大模型需要海量数据，如何保护用户隐私成为重要议题。算法偏见问题同样不容忽视，如果训练数据存在偏见，模型输出也可能延续甚至放大这些偏见。此外，AI技术的滥用风险也需要引起足够重视，深度伪造技术就是典型例子。

尽管面临挑战，人工智能的未来依然光明。多模态融合是重要发展方向，结合文本、图像、音频等多种信息源，AI系统将获得更全面的理解能力。边缘计算的兴起使得AI推理可以在终端设备上进行，降低了对云端算力的依赖。可解释性AI的研究也在推进，让AI的决策过程更加透明可信。''',
        'reference_summary': '''近年来人工智能技术取得突破性进展，大语言模型和计算机视觉能力不断提升。但AI发展也带来数据隐私、算法偏见和滥用风险等挑战。未来多模态融合、边缘计算和可解释性AI将是重要发展方向。'''
    },
    {
        'title': '新能源汽车市场分析',
        'text': '''中国新能源汽车市场持续高速增长。根据最新统计数据，2025年中国新能源汽车销量突破1200万辆，市场渗透率达到45%，连续多年位居全球第一。比亚迪、特斯拉、蔚来等品牌竞争激烈，产品线不断丰富，从经济型轿车到豪华SUV，覆盖了各个细分市场。

技术创新是推动行业发展的核心动力。电池技术持续进步，固态电池商业化进程加速，续航里程突破1000公里成为现实。智能驾驶技术快速发展，L3级自动驾驶已在部分城市开放道路测试，城市NOA（导航辅助驾驶）功能逐渐普及。充电基础设施也在完善，全国充电桩数量已超过800万个。

政策支持为行业发展提供了有力保障。购置税减免政策延续至2027年，各地方政府纷纷出台购车补贴措施。双碳目标的提出进一步加速了传统燃油车向新能源车的转型。但行业也面临产能过剩、价格战激烈等挑战，部分新势力车企资金链紧张，行业洗牌加速进行。''',
        'reference_summary': '''中国新能源汽车市场持续高速增长，2025年销量突破1200万辆，渗透率达45%。电池技术和智能驾驶创新推动行业发展，充电基础设施不断完善。政策支持和双碳目标提供保障，但行业也面临产能过剩和价格战挑战。'''
    }
]


def run_rouge_evaluation():
    """运行ROUGE评估（论文§6.3.2 表6-3/6-4）"""
    print("\n" + "=" * 60)
    print("  ROUGE评估测试")
    print("  对应论文§6.3.2：ROUGE指标计算")
    print("=" * 60)

    from textrank_algorithm import ImprovedTextRank

    all_results = []
    
    for idx, article in enumerate(TEST_ARTICLES):
        print(f"\n--- 测试文章 {idx+1}: {article['title']} ---")
        
        algo = ImprovedTextRank()
        result = algo.generate_summary(article['text'], sentence_count=3)
        
        hyp = result['summary_text']
        ref = article['reference_summary']
        
        if HAS_ROUGE_LIB:
            rouge = Rouge()
            scores = rouge.get_scores(hyp, ref)[0]
            print(f"  [rouge库] R-1 F1: {scores['rouge-1']['f']:.4f}, "
                  f"R-2 F1: {scores['rouge-2']['f']:.4f}, "
                  f"R-L F1: {scores['rouge-l']['f']:.4f}")
        
        scores = SimpleRouge.compute_all(ref, hyp)
        print(f"  [内置]   R-1 F1: {scores['rouge-1']['f1']:.4f}, "
              f"R-2 F1: {scores['rouge-2']['f1']:.4f}, "
              f"R-L F1: {scores['rouge-l']['f1']:.4f}")
        
        all_results.append({
            'title': article['title'],
            'original_len': len(article['text']),
            'summary_len': len(hyp),
            'rouge_scores': scores,
            'process_time_ms': result.get('process_time_ms', 0),
        })
    
    # 汇总表格
    print(f"\n{'='*70}")
    print(f"  ROUGE评估汇总表（对应论文表6-3）")
    print(f"{'='*70}")
    print(f"{'文章':<20} {'原文长':>8} {'摘要长':>8} {'R-1':>8} {'R-2':>8} {'R-L':>8} {'耗时':>8}")
    print(f"{'-'*70}")
    
    avg_r1, avg_r2, avg_rl = 0, 0, 0
    for r in all_results:
        s = r['rouge_scores']
        print(f"{r['title']:<18} {r['original_len']:>8} {r['summary_len']:>8} "
              f"{s['rouge-1']['f1']:>8.4f} {s['rouge-2']['f1']:>8.4f} "
              f"{s['rouge-l']['f1']:>8.4f} {r['process_time_ms']:>7}ms")
        avg_r1 += s['rouge-1']['f1']
        avg_r2 += s['rouge-2']['f1']
        avg_rl += s['rouge-l']['f1']
    
    n = len(all_results)
    if n > 0:
        print(f"{'-'*70}")
        print(f"{'平均值':<18} {'':>8} {'':>8} {avg_r1/n:>8.4f} {avg_r2/n:>8.4f} {avg_rl/n:>8.4f}")
    
    return all_results


def run_comparison_test():
    """对比实验：原始TextRank vs 改进TextRank（论文§6.3.2 表6-4）"""
    print("\n" + "=" * 60)
    print("  对比实验：原始TextRank vs 改进TextRank")
    print("  对应论文§6.3.2 表6-4")
    print("=" * 60)
    
    from textrank_algorithm import ImprovedTextRank
    
    # 原始TextRank（无位置权重）
    original_algo = ImprovedTextRank(
        title_weight=1.0,
        first_para_weight=1.0,
        last_para_weight=1.0,
    )
    
    # 改进TextRank（带位置权重，论文配置）
    improved_algo = ImprovedTextRank(
        title_weight=1.5,
        first_para_weight=1.3,
        last_para_weight=1.1,
    )
    
    print(f"\n{'文章':<16} | {'原始R-1':>9} | {'改进R-1':>9} | {'提升':>8} | {'原始R-L':>9} | {'改进R-L':>9} | {'提升':>8}")
    print("-" * 100)
    
    for article in TEST_ARTICLES:
        ref = article['reference_summary']
        
        orig_result = original_algo.generate_summary(article['text'], 3)
        impr_result = improved_algo.generate_summary(article['text'], 3)
        
        orig_scores = SimpleRouge.compute_all(ref, orig_result['summary_text'])
        impr_scores = SimpleRouge.compute_all(ref, impr_result['summary_text'])
        
        r1_improve = impr_scores['rouge-1']['f1'] - orig_scores['rouge-1']['f1']
        rl_improve = impr_scores['rouge-l']['f1'] - orig_scores['rouge-l']['f1']
        
        print(f"{article['title']:<14} | {orig_scores['rouge-1']['f1']:>9.4f} | {impr_scores['rouge-1']['f1']:>9.4f} | {r1_improve:>+8.4f} | "
              f"{orig_scores['rouge-l']['f1']:>9.4f} | {impr_scores['rouge-l']['f1']:>9.4f} | {rl_improve:>+8.4f}")


def run_performance_test():
    """性能测试：不同长度文本的处理耗时（论文§6.3.1 表6-2）"""
    print("\n" + "=" * 60)
    print("  性能基准测试")
    print("  对应论文§6.3.1 表6-2：不同长度文本处理时间")
    print("=" * 60)
    
    from textrank_algorithm import ImprovedTextRank
    
    test_cases = [
        ('短文(<500字)', TEST_ARTICLES[0]['text'][:400]),
        ('中等(500-2000字)', TEST_ARTICLES[0]['text']),
        ('长文(>2000字)', TEST_ARTICLES[0]['text'] * 2),
    ]
    
    algo = ImprovedTextRank()
    
    print(f"\n{'类别':<18} {'字数':>8} {'句子数':>6} {'处理耗时(ms)':>14} {'每句耗时(ms)':>14}")
    print("-" * 65)
    
    for label, text in test_cases:
        times = []
        for _ in range(3):  # 取3次平均值
            start = time.time()
            result = algo.generate_summary(text, 3)
            elapsed = (time.time() - start) * 1000
            times.append(elapsed)
        
        avg_time = sum(times) / len(times)
        sent_count = result.get('total_sentences', 0)
        per_sent = avg_time / max(sent_count, 1)
        
        print(f"{label:<17} {len(text):>7} {sent_count:>6} {avg_time:>13.1f} {per_sent:>13.1f}")


def run_concurrent_test(workers=10):
    """并发测试（论文§6.3.1 性能要求）"""
    print(f"\n{'='*60}")
    print(f"  并发性能测试 ({workers}并发)")
    print(f"  对应论文§6.3.1：支持10并发用户")
    print(f"{'='*60}")
    
    from textrank_algorithm import ImprovedTextRank
    
    text = TEST_ARTICLES[0]['text']
    results = [None] * workers
    errors = []
    
    def worker(idx):
        try:
            start = time.time()
            algo = ImprovedTextRank()
            result = algo.generate_summary(text, 3)
            elapsed = (time.time() - start) * 1000
            results[idx] = {'index': idx, 'time': elapsed, 'ok': True}
        except Exception as e:
            errors.append(str(e))
            results[idx] = {'index': idx, 'time': 0, 'ok': False}
    
    threads = [threading.Thread(target=worker, args=(i,)) for i in range(workers)]
    start_all = time.time()
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    total_time = (time.time() - start_all) * 1000
    
    ok_count = sum(1 for r in results if r and r['ok'])
    times = [r['time'] for r in results if r and r['ok']]
    
    print(f"\n  并发数: {workers}")
    print(f"  成功: {ok_count}/{workers}")
    print(f"  总耗时: {total_time:.0f}ms")
    if times:
        print(f"  平均响应: {sum(times)/len(times):.0f}ms")
        print(f"  最大响应: {max(times):.0f}ms")
        print(f"  最小响应: {min(times):.0f}ms")
    if errors:
        print(f"  错误: {errors[:3]}")


def main():
    parser = argparse.ArgumentParser(description='ROUGE评估与性能测试')
    parser.add_argument('--test', action='store_true', help='运行完整测试套件')
    parser.add_argument('--rouge', nargs=2, metavar=('REF', 'HYP'), help='计算单组ROUGE')
    parser.add_argument('--compare', action='store_true', help='对比实验')
    parser.add_argument('--performance', action='store_true', help='性能基准测试')
    parser.add_argument('--concurrent', type=int, default=10, nargs='?', const=10, help='并发测试')
    args = parser.parse_args()

    if args.test:
        run_rouge_evaluation()
        run_comparison_test()
        run_performance_test()
        run_concurrent_test(args.concurrent)
    elif args.rouge:
        ref, hyp = args.rouge
        with open(ref, 'r', encoding='utf-8') as f:
            ref_text = f.read()
        with open(hyp, 'r', encoding='utf-8') as f:
            hyp_text = f.read()
        scores = SimpleRouge.compute_all(ref_text, hyp_text)
        print(json.dumps(scores, ensure_ascii=False, indent=2))
    elif args.compare:
        run_comparison_test()
    elif args.performance:
        run_performance_test()
    elif args.concurrent:
        run_concurrent_test(args.concurrent)
    else:
        # 默认运行完整测试
        run_rouge_evaluation()


if __name__ == '__main__':
    main()
