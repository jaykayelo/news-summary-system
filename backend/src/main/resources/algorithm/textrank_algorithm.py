# -*- coding: utf-8 -*-
"""
改进的 TextRank 算法实现 —— 新闻摘要自动生成系统核心算法模块

对应论文：
  §3.2 TextRank 算法原理
  §3.3 改进策略（位置权重+语义相似度+标题关联）
  §4.4 算法代码实现

调用方式（由 Java TextrankProcessor 通过 Runtime.exec 调用）：
  python textrank_algorithm.py --text "新闻正文..." --title "标题" --topN 5 --damping 0.85 --similarity 0.2 --stopwords_path stopwords.txt

输出格式（JSON stdout）：
  {
    "summary": ["句子1", "句子2", ...],
    "keywords": [{"word": "词", "weight": 0.123}, ...],
    "scores": [0.45, 0.32, ...],
    "sentence_count": 150,
    "summary_count": 5,
    "compression_ratio": 0.033,
    "elapsed_ms": 320
  }
"""

import sys
import json
import re
import math
import argparse
import time
from collections import defaultdict
from itertools import combinations


# ============================================================
# 1. 分句模块
# ============================================================

def split_sentences(text):
    """
    中英文分句：基于标点符号切分
    保留句子原始文本用于后续输出
    增强版：对超长英文段落做二次拆分
    """
    # 中文/英文标点分割
    pattern = r'(?<=[。！？!?\n])|(?<=[.!?]\s)'
    sentences = re.split(pattern, text)

    # 过滤空串和过短的句子（中文≥6字符，英文≥20字符）
    sentences = [s.strip() for s in sentences if len(s.strip()) >= 6]

    # ⚡ 对超长句子（>400字符）进行二次拆分
    result = []
    for sent in sentences:
        if len(sent) <= 400:
            result.append(sent)
        else:
            # 尝试按分号、逗号+空格、或连词拆分
            sub_parts = re.split(r'(?<=;\s)|(?<=:\s)|(?<=[,]\s+(?:and|but|or|however|moreover|furthermore|therefore|meanwhile|although|nevertheless|nonetheless)\s)', sent)
            if len(sub_parts) > 1:
                for part in sub_parts:
                    part = part.strip()
                    if len(part) >= 15:  # 二次拆分后最小长度放宽
                        result.append(part)
                    elif result:  # 太短则合并到上一句
                        result[-1] += ' ' + part
            else:
                # 拆不开了，按固定长度硬切（约200字符一段）
                words = sent.split()
                chunk = []
                chunk_len = 0
                for w in words:
                    chunk.append(w)
                    chunk_len += len(w) + 1
                    if chunk_len >= 200 and len(chunk) >= 5:
                        result.append(' '.join(chunk))
                        chunk = []
                        chunk_len = 0
                if chunk:
                    result.append(' '.join(chunk))

    return result


# ============================================================
# 2. 分词模块（简化版：基于jieba或纯文本分词）
# ============================================================

def tokenize(sentence, stopwords=None):
    """
    中英文分词：去除停用词、标点、空白
    返回有效词语列表
    """
    if stopwords is None:
        stopwords = set()

    # 去除标点符号（保留中文、英文、数字）
    cleaned = re.sub(r'[^\u4e00-\u9fa5a-zA-Z0-9]', ' ', sentence)
    words = cleaned.split()

    # 过滤停用词和短词
    result = []
    for w in words:
        w_lower = w.lower().strip()
        # 中文词≥1字即可，英文词需≥3字符才有意义
        if re.match(r'^[\u4e00-\u9fa5]+$', w):
            if len(w_lower) < 1: continue
        else:
            if len(w_lower) < 3: continue
        if w_lower in stopwords:
            continue
        result.append(w_lower)
    return result


# ============================================================
# 3. 改进的 TextRank 核心算法
# ============================================================

class ImprovedTextRank:
    """
    改进 TextRank 摘要算法

    改进点（对应论文 §3.3）：
      1. 位置权重因子：首句/尾句获得额外得分
      2. 语义相似度：基于词共现的 BMIS 相似度
      3. 标题关联：与标题相关的句子加权
    """

    def __init__(self, damping=0.85, similarity_threshold=0.2,
                 max_iterations=100, convergence=0.0001):
        self.damping = damping                    # 阻尼系数（通常 0.85）
        self.similarity_threshold = similarity_threshold  # 相似度阈值
        self.max_iterations = max_iterations       # 最大迭代次数
        self.convergence = convergence             # 收敛阈值

    def compute_similarity(self, sent1_words, sent2_words):
        """
        计算两个句子的相似度（基于词共现）
        使用 Jaccard 系数 + 词频加权的混合方法
        """
        if not sent1_words or not sent2_words:
            return 0.0

        set1 = set(sent1_words)
        set2 = set(sent2_words)

        # Jaccard 相似度
        intersection = len(set1 & set2)
        union = len(set1 | set2)
        jaccard = intersection / union if union > 0 else 0.0

        # 词频加权因子
        from collections import Counter
        counter1 = Counter(sent1_words)
        counter2 = Counter(sent2_words)

        shared_words = set1 & set2
        weighted_sum = 0
        for word in shared_words:
            weighted_sum += min(counter1[word], counter2[word])

        total_min = sum(min(counter1[w], counter2.get(w, 0)) for w in set1 | set2)
        weighted_sim = weighted_sum / total_min if total_min > 0 else 0.0

        # 混合相似度：60% Jaccard + 40% 加权
        return 0.6 * jaccard + 0.4 * weighted_sim

    def build_similarity_matrix(self, sentences_tokens):
        """
        构建句子相似度矩阵（邻接矩阵）
        只保留超过阈值的边以减少计算量
        """
        n = len(sentences_tokens)
        matrix = [[0.0] * n for _ in range(n)]

        for i in range(n):
            for j in range(i + 1, n):
                sim = self.compute_similarity(
                    sentences_tokens[i],
                    sentences_tokens[j]
                )
                if sim >= self.similarity_threshold:
                    matrix[i][j] = sim
                    matrix[j][i] = sim

        return matrix

    def compute_position_weights(self, n):
        """
        计算位置权重（首句和尾句更重要）

        权重公式：w(i) = 1.0 + alpha * exp(-i/beta) + gamma * (i == n-1)
          - 首句衰减权重
          - 尾句固定加分
        """
        weights = []
        for i in range(n):
            w = 1.0
            # 首句权重：指数衰减
            w += 0.5 * math.exp(-i / max(n * 0.3, 1))
            # 尾句权重
            if i == n - 1 and n > 2:
                w += 0.3
            weights.append(w)
        return weights

    def compute_title_relevance(self, sentences_tokens, title_words):
        """
        计算每个句子与标题的相关性得分
        """
        relevances = []
        title_set = set(title_words) if title_words else set()

        for tokens in sentences_tokens:
            if not title_set:
                relevances.append(1.0)  # 无标题时中性
                continue

            token_set = set(tokens)
            overlap = len(token_set & title_set)
            relevance = 1.0 + overlap * 0.2  # 每个标题词+0.2
            relevances.append(relevance)

        return relevances

    def rank(self, sentences_tokens, title_words=None, sentences_raw=None):
        """
        执行 TextRank 排序主流程

        返回：(scores列表, 相似度矩阵)
        """
        n = len(sentences_tokens)
        if n == 0:
            return [], []

        if n == 1:
            return [1.0], [[1.0]]

        # Step 1: 构建相似度矩阵
        matrix = self.build_similarity_matrix(sentences_tokens)

        # Step 2: 初始化分数（均匀分布）
        scores = [1.0 / n] * n

        # Step 3: 计算位置权重
        pos_weights = self.compute_position_weights(n)

        # Step 4: 计算标题相关性
        title_rel = self.compute_title_relevance(sentences_tokens, title_words)

        # Step 4.5: 计算长度惩罚因子（关键修复！）
        # 长句子不应该天然获得高分，需要惩罚超长句
        length_penalties = self.compute_length_penalty(sentences_raw if sentences_raw else [''] * n)

        # Step 5: 迭代计算（Power Method）
        for iteration in range(self.max_iterations):
            new_scores = []
            max_diff = 0.0

            for i in range(n):
                # 汇聚来自邻居节点的分数
                rank_sum = 0.0
                for j in range(n):
                    if i != j and matrix[i][j] > 0:
                        # 出度归一化
                        out_degree = sum(matrix[j][k] for k in range(n) if matrix[j][k] > 0)
                        if out_degree > 0:
                            rank_sum += matrix[i][j] * scores[j] / out_degree

                # TextRank 公式（含改进因子）
                score = (1 - self.damping) + self.damping * rank_sum
                # 应用位置权重
                score *= pos_weights[i]
                # 应用标题相关性
                score *= title_rel[i]
                # ⚡ 应用长度惩罚（新增）
                score *= length_penalties[i]

                new_scores.append(score)
                max_diff = max(max_diff, abs(score - scores[i]))

            scores = new_scores

            # 收敛判断
            if max_diff < self.convergence:
                break

        return scores, matrix

    def compute_length_penalty(self, raw_sentences):
        """
        计算句子长度惩罚因子

        核心问题：英文/长文本中，一个"句子"可能包含几百个单词，
        这种超长句在TextRank中天然占优势（词多→相似度高→分数高），
        导致摘要变成整段原文。

        策略：
        - 最优长度区间：中文30~120字，英文15~80词 → 惩罚系数1.0（不惩罚）
        - 超过最优区间：指数衰减，越长惩罚越重
        - 过短句子（<10字符）：轻微降权（信息量不足）

        返回每个句子的惩罚系数（0.1 ~ 1.0）
        """
        penalties = []
        for sent in raw_sentences:
            length = len(sent.strip())

            # 判断是中文为主还是英文为主
            chinese_chars = sum(1 for c in sent if '\u4e00' <= c <= '\u9fa5')
            english_words = len([w for w in sent.split() if len(w) >= 3])

            if chinese_chars > english_words * 2:
                # 中文文本
                optimal_min, optimal_max = 20, 150
                hard_max = 400
            elif english_words > chinese_chars:
                # 英文文本
                optimal_min, optimal_max = 15, 120
                hard_max = 500
            else:
                # 混合文本
                optimal_min, optimal_max = 20, 150
                hard_max = 450

            if length < optimal_min:
                # 过短：信息量不足，轻度降权
                penalty = 0.7 + 0.3 * (length / optimal_min)
            elif length <= optimal_max:
                # 最优区间：不惩罚
                penalty = 1.0
            elif length <= hard_max:
                # 超长：指数衰减
                excess_ratio = (length - optimal_max) / (hard_max - optimal_max)
                penalty = math.pow(0.3, excess_ratio)  # 从1.0衰减到0.3
                penalty = max(penalty, 0.25)  # 下限保底
            else:
                # 极长：重度惩罚
                penalty = 0.15

            penalties.append(round(penalty, 4))

        return penalties


# ============================================================
# 4. 关键词提取（辅助功能）
# ============================================================

def extract_keywords(text_tokens, top_k=10):
    """
    基于 TF-IDF 思想的简单关键词提取
    统计词频并按频率排序
    """
    from collections import Counter
    counter = Counter(text_tokens)
    total = sum(counter.values())

    keywords = []
    for word, count in counter.most_common(top_k * 3):
        weight = count / total if total > 0 else 0
        keywords.append({
            "word": word,
            "weight": round(weight, 6),
            "count": count
        })

    # 按 weight 排序取 top_k
    keywords.sort(key=lambda x: x["weight"], reverse=True)
    return keywords[:top_k]


# ============================================================
# 5. 停用词加载
# ============================================================

def load_stopwords(filepath=None):
    """
    加载停用词表（中英文通用）
    如果文件不存在，使用内置最小停用词集
    """
    builtin_stopwords = {
        # ===== 中文停用词 =====
        '的', '了', '在', '是', '我', '有', '和', '就',
        '不', '人', '都', '一', '一个', '上', '也', '很',
        '到', '说', '要', '去', '你', '会', '着', '没有',
        '看', '好', '自己', '这', '他', '她', '它', '们',
        '那', '被', '从', '把', '对', '与', '而', '但',
        '以', '及', '或', '等', '之', '其', '所', '于',
        '中', '为', '能', '可', '这个', '那个', '什么',
        '怎么', '如何', '为什么', '因为', '所以', '如果',
        '虽然', '但是', '然而', '因此', '并且', '然后',
        '可以', '可能', '应该', '已经', '正在', '将要',
        '我们', '你们', '他们', '它们', '这个', '这样',
        '那样', '这些', '那些', '这里', '那里', '哪里',
        '哪个', '些', '更', '最', '太', '非常', '十分',
        '比较', '稍微', '相当', '几乎', '大概', '大约',
        '让', '给', '向', '往', '用', '通过', '根据',
        '关于', '由于', '对于', '至于', '按照', '依照',
        '随着', '除了', '包括', '以及', '或者', '还是',
        '不仅', '而且', '即使', '哪怕', '无论', '不管',
        '只要', '除非', '否则', '与此同时', '事实上',
        '首先', '其次', '最后', '总之', '综上', '另外',
        '此外', '同时', '之后', '之前', '期间', '目前',
        '现在', '当时', '后来', '随后', '接着', '于是',
        '表示', '进行', '出现', '发生', '使得', '引起',
        '认为', '指出', '强调', '说明', '介绍', '报道',
        '获悉', '据悉', '据了解', '据统计', '数据显示',
        '相关', '有关', '涉及', '所谓', '某种', '某些',
        '各位', '本', '该', '此', '每', '各', '某', '另',

        # ===== 英文停用词（核心200+）=====
        # 冠词
        'a', 'an', 'the',
        # 代词
        'i', 'me', 'my', 'myself', 'we', 'our', 'ours', 'ourselves',
        'you', 'your', 'yours', 'yourself', 'yourselves',
        'he', 'him', 'his', 'himself', 'she', 'her', 'hers', 'herself',
        'it', 'its', 'itself', 'they', 'them', 'their', 'theirs', 'themselves',
        'this', 'that', 'these', 'those', 'what', 'who', 'whom', 'which',
        # be动词
        'am', 'is', 'are', 'was', 'were', 'be', 'been', 'being',
        'have', 'has', 'had', 'having', 'do', 'does', 'did', 'doing',
        # 常用动词
        'will', 'would', 'shall', 'should', 'may', 'might', 'must', 'can', 'could',
        'get', 'got', 'go', 'went', 'gone', 'going', 'come', 'came', 'coming',
        'make', 'made', 'making', 'know', 'knew', 'known', 'knowing',
        'think', 'thought', 'thinking', 'take', 'took', 'taken', 'taking',
        'see', 'saw', 'seen', 'seeing', 'want', 'wanted', 'wanting',
        'use', 'used', 'using', 'find', 'found', 'finding', 'give', 'gave', 'given', 'giving',
        'tell', 'told', 'telling', 'work', 'worked', 'working', 'call', 'called', 'calling',
        'try', 'tried', 'trying', 'ask', 'asked', 'asking', 'need', 'needed', 'needing',
        'feel', 'felt', 'feeling', 'become', 'became', 'becoming', 'leave', 'left', 'leaving',
        'put', 'putting', 'mean', 'meant', 'meaning', 'keep', 'kept', 'keeping',
        'let', 'letting', 'begin', 'began', 'begun', 'beginning', 'seem', 'seemed', 'seeming',
        'help', 'helped', 'helping', 'show', 'showed', 'shown', 'showing',
        'hear', 'heard', 'hearing', 'play', 'played', 'playing', 'run', 'ran', 'running',
        'move', 'moved', 'moving', 'live', 'lived', 'living', 'believe', 'believed', 'believing',
        'bring', 'brought', 'bringing', 'happen', 'happened', 'happening', 'write', 'wrote', 'writing',
        'provide', 'provided', 'providing', 'sit', 'sat', 'sitting', 'stand', 'stood', 'standing',
        'lose', 'lost', 'losing', 'pay', 'paid', 'paying', 'meet', 'met', 'meeting',
        'include', 'included', 'including', 'continue', 'continued', 'continuing',
        'set', 'setting', 'learn', 'learned', 'learning', 'change', 'changed', 'changing',
        'lead', 'led', 'leading', 'understand', 'understood', 'understanding', 'watch', 'watched', 'watching',
        'follow', 'followed', 'following', 'stop', 'stopped', 'stopping', 'create', 'created', 'creating',
        'speak', 'spoke', 'speaking', 'read', 'reading', 'allow', 'allowed', 'allowing',
        'add', 'added', 'adding', 'spend', 'spent', 'spending', 'grow', 'grew', 'growing',
        'open', 'opened', 'opening', 'walk', 'walked', 'walking', 'win', 'won', 'winning',
        'offer', 'offered', 'offering', 'remember', 'remembered', 'remembering',
        'love', 'loved', 'loving', 'consider', 'considered', 'considering', 'appear', 'appeared', 'appearing',
        'buy', 'bought', 'buying', 'wait', 'waited', 'waiting', 'serve', 'served', 'serving',
        'die', 'died', 'dying', 'send', 'sent', 'sending', 'expect', 'expected', 'expecting',
        'build', 'built', 'building', 'stay', 'stayed', 'staying', 'fall', 'fell', 'falling',
        'cut', 'cutting', 'reach', 'reached', 'reaching', 'kill', 'killed', 'killing',
        'remain', 'remained', 'remaining', 'suggest', 'suggested', 'suggesting',
        'raise', 'raised', 'raising', 'pass', 'passed', 'passing', 'sell', 'sold', 'selling',
        'require', 'required', 'requiring', 'report', 'reported', 'reporting',
        'decide', 'decided', 'deciding', 'pull', 'pulled', 'pulling',
        # 常用副词/介词/连词
        'not', 'no', 'nor', 'only', 'own', 'same', 'so', 'than', 'too', 'very',
        'just', 'also', 'now', 'here', 'there', 'then', 'once', 'any', 'each',
        'every', 'both', 'few', 'more', 'most', 'other', 'some', 'such',
        'above', 'below', 'between', 'through', 'during', 'before', 'after',
        'about', 'against', 'into', 'over', 'under', 'again', 'further',
        'out', 'up', 'down', 'off', 'away', 'back', 'around', 'along',
        'across', 'behind', 'beside', 'near', 'inside', 'outside', 'toward',
        'and', 'but', 'if', 'or', 'because', 'as', 'until', 'while',
        'of', 'at', 'by', 'for', 'with', 'about', 'against', 'between',
        'into', 'through', 'from', 'to', 'on', 'in', 'when', 'where',
        'why', 'how', 'all', 'each', 'every', 'both', 'either', 'neither',
        'much', 'many', 'several', 'enough', 'still', 'already', 'yet',
        'always', 'never', 'often', 'usually', 'sometimes', 'perhaps',
        'maybe', 'certainly', 'probably', 'actually', 'really', 'indeed',
        'however', 'although', 'though', 'whether', 'unless', 'until',
        'since', 'even', 'also', 'rather', 'quite', 'almost', 'nearly',
        # 形容词/名词高频词
        'new', 'old', 'good', 'bad', 'big', 'small', 'long', 'short',
        'high', 'low', 'right', 'wrong', 'first', 'last', 'next',
        'time', 'year', 'day', 'way', 'people', 'man', 'woman',
        'child', 'world', 'life', 'hand', 'part', 'place', 'case',
        'week', 'thing', 'point', 'company', 'group', 'problem',
        'fact', 'area', 'moment', 'night', 'room', 'word', 'service',
        'friend', 'power', 'hour', 'game', 'line', 'end', 'member',
        'name', 'team', 'idea', 'kid', 'body', 'information', 'back',
        'parent', 'face', 'others', 'level', 'office', 'door', 'health',
        'person', 'art', 'war', 'history', 'party', 'result', 'change',
        'reason', 'morning', 'research', 'girl', 'guy', 'moment',
        'air', 'teacher', 'force', 'education',
    }

    if filepath:
        try:
            with open(filepath, 'r', encoding='utf-8') as f:
                custom_stopwords = set(line.strip() for line in f if line.strip())
                return custom_stopwords if custom_stopwords else builtin_stopwords
        except Exception:
            pass

    return builtin_stopwords


# ============================================================
# 6. 主函数入口
# ============================================================

def main():
    parser = argparse.ArgumentParser(description='改进TextRank摘要算法')
    parser.add_argument('--text', required=True, help='待摘要的新闻正文')
    parser.add_argument('--title', default='', help='新闻标题（可选，用于标题关联加权）')
    parser.add_argument('--topN', type=int, default=5, help='摘要句数上限')
    parser.add_argument('--damping', type=float, default=0.85, help='阻尼系数')
    parser.add_argument('--similarity', type=float, default=0.2, help='相似度阈值')
    parser.add_argument('--stopwords_path', default='', help='停用词文件路径')

    args = parser.parse_args()

    start_time = time.time()

    # 1. 加载停用词
    stopwords = load_stopwords(args.stopwords_path if args.stopwords_path else None)

    # 2. 分句
    sentences = split_sentences(args.text)
    sentence_count = len(sentences)

    if sentence_count == 0:
        result = {
            "summary": [],
            "keywords": [],
            "scores": [],
            "sentence_count": 0,
            "summary_count": 0,
            "compression_ratio": 0.0,
            "elapsed_ms": int((time.time() - start_time) * 1000),
            "error": "文本过短或无法分句"
        }
        print(json.dumps(result, ensure_ascii=False))
        return

    # 3. 分词（所有句子）
    sentences_tokens = [tokenize(s, stopwords) for s in sentences]

    # 4. 标题分词
    title_words = tokenize(args.title, stopwords) if args.title else []

    # 5. 执行 TextRank 排序（传入原始句子用于长度惩罚）
    tr = ImprovedTextRank(
        damping=args.damping,
        similarity_threshold=args.similarity
    )
    scores, matrix = tr.rank(sentences_tokens, title_words, sentences_raw=sentences)

    # 6. 选出 Top-N 句子（带长度控制和压缩比约束）
    scored_indices = list(enumerate(scores))
    scored_indices.sort(key=lambda x: x[1], reverse=True)

    top_n = min(args.topN, sentence_count)

    # ⚡ 智能选句：优先选分数高且长度适中的句子
    selected_indices = []
    current_summary_len = 0
    target_max_ratio = 0.35  # 摘要不超过原文35%
    original_len = len(args.text)

    for idx, score in scored_indices:
        if len(selected_indices) >= top_n:
            break
        sent_len = len(sentences[idx])
        # 单句不超过300字符（英文）或200字符（中文）
        chinese_chars = sum(1 for c in sentences[idx] if '\u4e00' <= c <= sentences[idx] <= '\u9fa5')
        single_limit = 250 if chinese_chars > 5 else 400

        # 检查添加此句后是否超压缩比上限
        new_total = current_summary_len + sent_len
        if new_total / original_len <= target_max_ratio and sent_len <= single_limit * 2:
            selected_indices.append(idx)
            current_summary_len = new_total

    # 如果没选够（所有短句加起来也太少），放宽限制补足
    if len(selected_indices) < top_n:
        for idx, score in scored_indices:
            if idx not in selected_indices:
                selected_indices.append(idx)
                if len(selected_indices) >= top_n:
                    break

    selected_indices.sort()  # 保持原文顺序
    summary = [sentences[idx] for idx in selected_indices]
    summary_scores = [scores[idx] for idx in selected_indices]

    # 7. 提取关键词
    all_tokens = []
    for tokens in sentences_tokens:
        all_tokens.extend(tokens)
    keywords = extract_keywords(all_tokens, top_k=10)

    # 8. 计算压缩率
    original_len = len(args.text)
    summary_len = sum(len(s) for s in summary)
    compression_ratio = round(summary_len / original_len, 4) if original_len > 0 else 0.0

    elapsed_ms = int((time.time() - start_time) * 1000)

    # 9. 构建结果 JSON
    result = {
        "summary": summary,
        "keywords": keywords,
        "scores": [round(s, 6) for s in summary_scores],
        "all_sentence_scores": [round(s, 6) for s in scores],
        "sentence_count": sentence_count,
        "summary_count": len(summary),
        "compression_ratio": compression_ratio,
        "elapsed_ms": elapsed_ms
    }

    print(json.dumps(result, ensure_ascii=False))


if __name__ == '__main__':
    main()
