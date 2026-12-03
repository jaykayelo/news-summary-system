#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
改进TextRank算法 - 新闻摘要自动生成核心模块

对应论文：
  §4.4 算法设计（4.4.1~4.4.6）
  §5.4 算法模块实现
  §6.3 实验结果与分析

核心改进点（论文§4.4节）：
  1. 位置权重融合：标题句×1.5，首段×1.3，末段×1.1（§4.4.1）
  2. TF-IDF加权向量化：TfidfVectorizer(max_features=5000, ngram_range=(1,2))（§4.4.2）
  3. 相似度阈值过滤：θ=0.1构建稀疏图（§4.4.3）
  4. TextRank迭代排序：d=0.85, ε=1e-4（§4.4.4）
  5. 摘要重排：按原文顺序输出Top-K句（§4.4.6）

使用方式：
  python textrank_algorithm.py --json '{"text": "...", "sentence_count": 3}'
  python textrank_algorithm.py --file input.txt
"""

import argparse
import json
import re
import sys
import io
import warnings
import logging
import time

# 🌟 1. 强行把报错和警告丢进垃圾桶
warnings.filterwarnings("ignore")
logging.getLogger('jieba').setLevel(logging.ERROR)

# 🌟 2. 强制输出使用 UTF-8，彻底解决问号乱码
if sys.platform.startswith('win'):
    sys.stdout = io.TextIOWrapper(sys.stdout.buffer, encoding='utf-8')

# ============================================================
# 依赖导入（带降级处理）
# ============================================================
try:
    import jieba
    import jieba.posseg as pseg
    # 🌟 3. 彻底关掉 jieba 的加载日志（那些 Loading model...）
    jieba.setLogLevel(logging.ERROR)
except ImportError:
    print("ERROR: 请安装jieba: pip install jieba", file=sys.stderr)
    sys.exit(1)

try:
    import numpy as np
    HAS_NUMPY = True
except ImportError:
    HAS_NUMPY = False
    print("WARNING: NumPy未安装，将使用纯Python计算", file=sys.stderr)

try:
    from sklearn.feature_extraction.text import TfidfVectorizer
    from sklearn.metrics.pairwise import cosine_similarity
    HAS_SKLEARN = True
except ImportError:
    HAS_SKLEARN = False
    print("WARNING: scikit-learn未安装，将使用简化版TF-IDF", file=sys.stderr)


# ============================================================
#  默认停用词表（当数据库不可用时的备用）
# ============================================================
DEFAULT_STOPWORDS = set([
    '的', '了', '在', '是', '我', '有', '和', '就', '不', '人', '都', '一', '一个',
    '上', '也', '到', '说', '要', '去', '你', '会', '着', '没有', '看', '好', '自己',
    '这', '他', '她', '它', '们', '那', '被', '从', '把', '对', '为', '以', '但',
    '而', '或', '与', '及', '等', '中', '之', '所', '于', '得', '地', '呢', '吧',
    '啊', '吗', '哦', '哈', '嘛', '哇', '呀', '么', '可以', '这个', '什么', '如果',
    '因为', '所以', '但是', '不过', '然后', '已经', '还', '正在', '现在', '将',
    '更', '最', '很', '非常', '比较', '稍微', '进行', '通过', '根据', '关于', '由于',
    '其中', '这样', '如何', '为什么', '多少', '一些', '这些', '那些', '某个', '每个',
    '可能', '应该', '能够', '需要', '使用', '以及', '或者', '并且', '因此', '此外',
    '同时', '目前', '以来', '方面', '情况', '问题', '工作', '表示', '认为', '指出',
    '报道', '称', '据', '显示', '介绍', '分析', '了解', '做出', '提出', '开展'
])


class ImprovedTextRank:
    """
    改进TextRank算法实现类
    
    对应论文§4.4节全部算法流程：
      §4.4.1 位置权重融合策略
      §4.4.2 TF-IDF加权与相似度计算
      §4.4.3 句子图构建（稀疏矩阵）
      §4.4.4 TextRank迭代公式
      §4.4.5 关键词提取
      §4.4.6 摘要生成完整流程
    """

    def __init__(self, similarity_threshold=0.10, damping_factor=0.85,
                 title_weight=1.5, first_para_weight=1.3, last_para_weight=1.1,
                 convergence_threshold=1e-4, max_iterations=100,
                 stopwords=None):
        """
        初始化算法参数
        
        Args:
            similarity_threshold:   相似度阈值θ（论文§4.4.2 默认0.1）
            damping_factor:         阻尼系数d（论文§4.4.4 默认0.85）
            title_weight:           标题句权重（论文§4.4.1 默认1.5）
            first_para_weight:      首段句权重（论文§4.4.1 默认1.3）
            last_para_weight:       末段句权重（论文§4.4.1 默认1.1）
            convergence_threshold:  收敛阈值ε（论文§4.4.4 默认1e-4）
            max_iterations:         最大迭代次数（默认100）
            stopwords:              停用词集合（None则使用默认）
        """
        self.theta = similarity_threshold       # θ = 0.1
        self.d = damping_factor                 # d = 0.85
        self.w_title = title_weight             # ×1.5
        self.w_first = first_para_weight        # ×1.3
        self.w_last = last_para_weight          # ×1.1
        self.epsilon = convergence_threshold    # ε = 1e-4
        self.max_iter = max_iterations
        self.stopwords = stopwords or DEFAULT_STOPWORDS

    # ================================================================
    #  步骤1：文本预处理（论文§4.4.6 第一步）
    # ================================================================
    def preprocess(self, text):
        """
        文本清洗与分句
        
        处理步骤：
          1. 去除多余空白、特殊字符
          2. 按中文标点分句（。！？\n）
          3. 过滤过短/过长的句子
          4. 识别段落结构（用于位置权重计算）
        
        Returns:
            sentences: 句子列表
            paragraphs: 段落边界列表
        """
        # 清洗文本
        text = re.sub(r'[\r\t]+', '', text)           # 去除\r和tab
        text = re.sub(r'\s+', ' ', text)               # 合并空白
        # 🌟 修复：保留中文标点用于分句，只去除真正无用的特殊字符
        text = re.sub(r"[^\u4e00-\u9fa5a-zA-Z0-9，。！？、；：\"'“”‘’（）【】《》\s.,!?;:()\[\]—\-]", '', text)
        
        # 分句（按中文句号、感叹号、问号、换行）
        raw_sentences = re.split(r'(?<=[。！？\n])', text)
        
        # 过滤有效句子（长度>=5个字符）
        sentences = []
        for s in raw_sentences:
            s = s.strip()
            if len(s) >= 5:
                sentences.append(s)
        
        # 识别段落边界（按双换行或空行分割）
        paragraphs = re.split(r'\n\s*\n|\n{2,}', text)
        para_bounds = []
        pos = 0
        for p in paragraphs:
            p_clean = p.strip()
            if not p_clean:
                continue
            # 找这段包含哪些句子
            start_pos = len(para_bounds)
            # 简化处理：每段约含句子数
            para_sent_count = len(re.split(r'(?<=[。！？])', p_clean))
            para_bounds.append((start_pos, start_pos + max(1, para_sent_count)))
            pos += para_sent_count
        
        return sentences, para_bounds, len(sentences)

    # ================================================================
    #  步骤2：jieba分词 + 停用词过滤（论文§4.4.6 第二步）
    # ================================================================
    def tokenize(self, sentences):
        """
        对每个句子进行分词并统计词频（支持中英文双语）
        """
        # 🌟 英文停用词表（覆盖高频虚词）
        EN_STOPWORDS = {'the','a','an','is','are','was','were','be','been','being',
                        'have','has','had','do','does','did','will','would','could',
                        'should','may','might','must','shall','can','need','dare',
                        'of','in','to','for','with','on','at','from','by','about',
                        'as','into','through','during','before','after','above','below',
                        'between','under','again','further','then','once','here',
                        'there','when','where','why','how','all','each','every',
                        'both','few','more','most','other','some','such','no','nor',
                        'not','only','own','same','so','than','too','very','just',
                        'and','but','if','or','because','until','while','this','that',
                        'these','those','it','its','he','him','his','she','her','hers',
                        'they','them','their','what','which','who','whom','i','me','my',
                        'we','us','our','you','your','also','however','therefore'}

        # 🌟 自动检测语言：中文占比 < 40% 则判定为英文文本
        full_text = ' '.join(sentences)
        chinese_chars = len(re.findall(r'[\u4e00-\u9fa5]', full_text))
        total_chars = len(re.sub(r'\s', '', full_text))
        is_english = total_chars > 0 and chinese_chars / total_chars < 0.4

        tokenized_sentences = []
        word_freq = {}

        for sent in sentences:
            if is_english:
                # 🌟 英文：正则提取单词 + 过滤英文停用词
                words = re.findall(r'[a-zA-Z]{2,}', sent.lower())
                filtered = [w for w in words if w not in EN_STOPWORDS]
            else:
                # 中文：jieba 分词 + 中文停用词过滤
                words = jieba.lcut(sent)
                filtered = []
                for w in words:
                    w = w.strip()
                    if (len(w) < 2 and not re.match(r'[\u4e00-\u9fa5]{2,}', w)):
                        continue
                    if w in self.stopwords:
                        continue
                    if re.match(r'^[\d\s\.]+$', w):
                        continue
                    filtered.append(w)

            for w in filtered:
                word_freq[w] = word_freq.get(w, 0) + 1

            tokenized_sentences.append(filtered)

        return tokenized_sentences, word_freq

    # ================================================================
    #  步骤3：TF-IDF向量化 + 余弦相似度（论文§4.4.2~§4.4.3）
    # ================================================================
    def compute_similarity_matrix(self, tokenized_sentences):
        """
        计算句子间TF-IDF余弦相似度矩阵
        
        对应论文§4.4.2：
          - TfidfVectorizer(max_features=5000, ngram_range=(1,2))
          - smooth_idf=True, min_df=2
          
        对应论文§4.4.3：
          - 相似度<θ(0.1)的边置零（稀疏存储）
        
        Args:
            tokenized_sentences: 分词后的句子列表
            
        Returns:
            sim_matrix: N×N相似度矩阵（numpy array或list of lists）
            edge_count: 有效边数（相似度>=θ的边数）
        """
        # 将分词结果还原为文本（用于TfidfVectorizer输入）
        docs = [' '.join(tokens) for tokens in tokenized_sentences]
        
        if HAS_SKLEARN:
            # 使用scikit-learn的TfidfVectorizer（论文标准配置）
            vectorizer = TfidfVectorizer(
                max_features=5000,        # 论文§4.4.2: 最大特征数5000
                ngram_range=(1, 2),        # 论文§4.4.2: 一元和二元语法
                smooth_idf=True,           # 论文§4.4.2: 平滑IDF
                min_df=1,                  # 最小文档频率（短文本时设为1）
                sublinear_tf=True,         # 对数TF缩放
            )
            tfidf_matrix = vectorizer.fit_transform(docs)
            
            # 计算余弦相似度矩阵
            sim_matrix = cosine_similarity(tfidf_matrix)
            
            if HAS_NUMPY:
                sim_matrix = np.array(sim_matrix)
        else:
            # 降级方案：使用简化的词频共现计算相似度
            sim_matrix = self._simple_similarity(tokenized_sentences)
        
        # 应用阈值θ过滤（论文§4.4.3：构建稀疏图）
        edge_count = 0
        n = len(tokenized_sentences)
        for i in range(n):
            for j in range(n):
                if i != j and sim_matrix[i][j] >= self.theta:
                    edge_count += 1
                elif i != j:
                    sim_matrix[i][j] = 0.0
        
        return sim_matrix, edge_count

    def _simple_similarity(self, tokenized_sentences):
        """简化版相似度计算（无sklearn时的降级方案）"""
        n = len(tokenized_sentences)
        matrix = [[0.0] * n for _ in range(n)]
        
        for i in range(n):
            for j in range(i, n):
                if i == j:
                    matrix[i][i] = 1.0
                    continue
                
                set_i = set(tokenized_sentences[i])
                set_j = set(tokenized_sentences[j])
                
                if not set_i or not set_j:
                    continue
                
                # Jaccard相似度作为近似
                intersection = len(set_i & set_j)
                union = len(set_i | set_j)
                sim = intersection / union if union > 0 else 0
                
                matrix[i][j] = sim
                matrix[j][i] = sim
        
        return matrix

    # ================================================================
    #  步骤4：位置权重融合（论文§4.4.1）
    # ================================================================
    def compute_position_weights(self, sentences, para_bounds):
        """
        计算每个句子的位置权重
        
        对应论文§4.4.1 表4-7：
          - 标题句/首句：×1.5
          - 第一段句子：×1.3
          - 最后一段句子：×1.1
          - 其他句子：×1.0
        
        Args:
            sentences: 句子列表
            para_bounds: 段落边界列表 [(start_idx, end_idx), ...]
            
        Returns:
            position_weights: 每个句子的位置权重列表
        """
        n = len(sentences)
        position_weights = [1.0] * n
        total_paras = len(para_bounds)
        
        if total_paras == 0:
            # 无法识别段落时，仅对首尾句加权重
            if n > 0:
                position_weights[0] = self.w_title  # 首句视为标题句
            if n > 1:
                position_weights[-1] = self.w_last
            return position_weights
        
        first_para_start, first_para_end = para_bounds[0]
        last_para_start, last_para_end = para_bounds[-1]
        
        for i in range(n):
            # 标题句/首句（整篇的第一个句子）
            if i == 0:
                position_weights[i] = self.w_title  # ×1.5
            # 第一段内的句子
            elif first_para_start <= i < first_para_end:
                position_weights[i] = self.w_first   # ×1.3
            # 最后一段内的句子
            elif last_para_start <= i < last_para_end:
                position_weights[i] = self.w_last     # ×1.1
            # 其他句子保持默认1.0
            else:
                position_weights[i] = 1.0
        
        return position_weights

    # ================================================================
    #  步骤5：TextRank迭代排序（论文§4.4.4 公式4-3）
    # ================================================================
    def textrank_iterate(self, sim_matrix, position_weights):
        """
        TextRank迭代算法（融合位置权重的改进版）
        
        对应论文§4.4.4 公式(4-3)：
          WS(Vi) = (1-d) + d × Σ(wji×WS(Vj)/Σwjk) + α×PW(Vi)
        
        其中：
          d = 0.85（阻尼系数）
          wji = 句子j到i的边权重（相似度）
          PW(Vi) = 位置权重（§4.4.1计算的值）
          α = 位置权重融合系数（本文取0.15）
        
        Args:
            sim_matrix: N×N相似度矩阵
            position_weights: 位置权重列表
            
        Returns:
            scores: 每个句子的TextRank得分
            iterations: 实际迭代次数
        """
        n = len(sim_matrix)
        if n == 0:
            return [], 0
        
        # 初始化得分（所有句子初始得分为1.0）
        scores = [1.0] * n
        alpha = 0.15  # 位置权重融合系数
        
        for iteration in range(self.max_iter):
            new_scores = []
            max_diff = 0.0
            
            for i in range(n):
                # 公式(4-3)：求和部分 - 所有指向节点i的边的贡献
                sum_incoming = 0.0
                sum_outgoing = 0.0
                
                for j in range(n):
                    if i == j:
                        continue
                    weight = sim_matrix[j][i]  # j→i的边权重
                    if weight > 0:
                        sum_outgoing_total = sum(sim_matrix[j][k] for k in range(n) if k != j and sim_matrix[j][k] > 0)
                        if sum_outgoing_total > 0:
                            sum_incoming += weight * scores[j] / sum_outgoing_total
                
                # 改进TextRank公式：基础分 + 传递分 + 位置权重加分
                rank_score = (1 - self.d) + self.d * sum_incoming + alpha * (position_weights[i] - 1.0)
                new_scores.append(rank_score)
                
                # 计算收敛差值
                diff = abs(rank_score - scores[i])
                if diff > max_diff:
                    max_diff = diff
            
            scores = new_scores
            
            # 收敛判断（论文§4.4.4：|WS(t+1)-WS(t)| < ε）
            if max_diff < self.epsilon:
                return scores, iteration + 1
        
        return scores, self.max_iter

    # ================================================================
    #  步骤6：关键词提取（论文§4.4.5）
    # ================================================================
    def extract_keywords(self, word_freq, top_k=10):
        """
        基于词频提取关键词
        
        Args:
            word_freq: 词频字典
            top_k: 返回前K个关键词
            
        Returns:
            keywords: [(word, weight), ...] 按权重降序排列
        """
        if not word_freq:
            return []
        
        # 按词频排序
        sorted_words = sorted(word_freq.items(), key=lambda x: x[1], reverse=True)
        
        total = sum(word_freq.values())
        keywords = []
        for i, (word, freq) in enumerate(sorted_words[:top_k]):
            weight = freq / total if total > 0 else 0
            keywords.append({
                'word': word,
                'weight': round(weight, 6),
                'rank': i + 1
            })
        
        return keywords

    # ================================================================
    #  主流程：生成摘要（论文§4.4.6 图4-3算法流程图）
    # ================================================================
    def generate_summary(self, text, sentence_count=3):
        """
        执行完整的摘要生成流程
        
        流程（对应论文§4.4.6 图4-3）：
          Step 1: 文本预处理 → 分句 + 段落识别
          Step 2: jieba分词 + 停用词过滤
          Step 3: TF-IDF向量化 + 余弦相似度
          Step 4: 构建句子图 + 位置权重融合
          Step 5: TextRank迭代排序
          Step 6: 提取Top-K关键句 + 按原文顺序重排
        
        Args:
            text: 原始新闻文本
            sentence_count: 提取句子数量（2/3/5）
            
        Returns:
            dict: 包含摘要、句子信息、关键词、相似度矩阵等完整结果
        """
        start_time = time.time()
        
        # ---- Step 1: 文本预处理 ----
        sentences, para_bounds, total_sents = self.preprocess(text)
        if total_sents == 0:
            # 不再用「原文前100字」冒充摘要，直接报错让上层提示用户
            return {'error': '未能从文本中切分出有效句子'}
        
        # 如果句子数<=目标数量，直接返回所有句子
        if total_sents <= sentence_count:
            return self._return_all(text, sentences, sentence_count)
        
        # ---- Step 2: jieba分词 + 停用词过滤 ----
        tokenized_sentences, word_freq = self.tokenize(sentences)
        
        # ---- Step 3: TF-IDF + 相似度矩阵 ----
        sim_matrix, edge_count = self.compute_similarity_matrix(tokenized_sentences)
        
        # ---- Step 4: 位置权重融合 ----
        position_weights = self.compute_position_weights(sentences, para_bounds)
        
        # ---- Step 5: TextRank迭代 ----
        scores, iterations = self.textrank_iterate(sim_matrix, position_weights)
        
        # ---- Step 6: 提取Top-K + 按原文顺序重排 ----
        # 将句子索引和得分配对，按得分降序排列
        scored_sentences = list(enumerate(scores))
        scored_sentences.sort(key=lambda x: x[1], reverse=True)
        
        # 取Top-K句子的原始索引
        top_k_indices = [idx for idx, _ in scored_sentences[:sentence_count]]
        # 按原文顺序重排（论文§4.4.6强调的关键步骤！）
        top_k_indices.sort()
        
        # 组装结果
        result_sentences = []
        summary_text_parts = []
        for idx in top_k_indices:
            is_title = (idx == 0)
            is_first = (para_bounds and para_bounds[0][0] <= idx < para_bounds[0][1])
            is_last = (para_bounds and para_bounds[-1][0] <= idx < para_bounds[-1][1])
            
            sent_info = {
                'index': idx,
                'text': sentences[idx],
                'score': round(scores[idx], 6),
                'position_weight': round(position_weights[idx], 2),
                'final_score': round(scores[idx], 6),
                'is_title': is_title,
                'is_first_para': is_first,
                'is_last_para': is_last,
            }
            result_sentences.append(sent_info)
            summary_text_parts.append(sentences[idx])
        
        # 提取关键词
        keywords = self.extract_keywords(word_freq, top_k=min(15, total_sents))
        
        # 处理耗时
        process_time = int((time.time() - start_time) * 1000)
        
        # 构建相似度矩阵数据（供前端ECharts热力图使用）
        matrix_data = []
        if HAS_NUMPY:
            matrix_data = sim_matrix.tolist()
        elif isinstance(sim_matrix, list):
            matrix_data = sim_matrix
        else:
            matrix_data = [list(row) for row in sim_matrix]
        
        # 四舍五入到4位小数便于展示
        matrix_data = [[round(v, 4) for v in row] for row in matrix_data]
        
        # 全部句子的真实得分（详情页「句子权重」图、热力图标签使用）
        selected = set(top_k_indices)
        all_sentences = [{
            'index': i,
            'text': sentences[i],
            'score': round(scores[i], 6),
            'position_weight': round(position_weights[i], 2),
            'selected': i in selected,
        } for i in range(total_sents)]

        result = {
            'summary_text': ''.join(summary_text_parts),
            'sentences': result_sentences,
            'all_sentences': all_sentences,
            'ranked': True,
            'keywords': keywords,
            'similarity_matrix': {
                'size': total_sents,
                'labels': [f'S{i+1}' for i in range(total_sents)],
                'data': matrix_data,
                'edge_count': edge_count,
            },
            'similarity_threshold': self.theta,
            'damping_factor': self.d,
            'title_weight': self.w_title,
            'first_para_weight': self.w_first,
            'last_para_weight': self.w_last,
            'sentence_count': sentence_count,
            'total_sentences': total_sents,
            'iterations': iterations,
            'process_time_ms': process_time,
        }
        
        return result

    def _empty_result(self, text, sentence_count):
        """空结果处理"""
        return {
            'summary_text': text[:100] + ('...' if len(text) > 100 else ''),
            'sentences': [],
            'keywords': [],
            'similarity_matrix': {'size': 0, 'labels': [], 'data': [], 'edge_count': 0},
            'sentence_count': sentence_count,
            'total_sentences': 0,
            'process_time_ms': 0,
        }

    def _return_all(self, text, sentences, sentence_count):
        """句子不足时返回全部"""
        # 🌟 修复：即使句子不足也要提取关键词，保证词云能显示
        # 🌟 支持中英文双语关键词提取
        EN_STOPWORDS = {'the','a','an','is','are','was','were','be','been','being',
                        'have','has','had','do','does','did','will','would','could',
                        'of','in','to','for','with','on','at','from','by','about',
                        'as','into','through','during','before','after','above','below',
                        'under','again','further','then','once','here','there',
                        'when','where','why','how','all','each','every','both','few',
                        'more','most','other','some','such','no','nor','not','only',
                        'own','same','so','than','too','very','just','and','but',
                        'if','or','because','until','while','this','that','these',
                        'those','it','its','he','him','his','she','her','hers','they',
                        'them','their','what','which','who','whom','i','me','my','we',
                        'us','our','you','your','also','however','therefore'}
        full_text = ' '.join(sentences)
        chinese_chars = len(re.findall(r'[\u4e00-\u9fa5]', full_text))
        total_chars = len(re.sub(r'\s', '', full_text))
        is_english = total_chars > 0 and chinese_chars / total_chars < 0.4
        word_freq = {}
        for sent in sentences:
            if is_english:
                for w in re.findall(r'[a-zA-Z]{2,}', sent.lower()):
                    if w not in EN_STOPWORDS and len(w) >= 2:
                        word_freq[w] = word_freq.get(w, 0) + 1
            else:
                for w in jieba.lcut(sent):
                    if len(w) >= 2 and w not in self.stopwords:
                        word_freq[w] = word_freq.get(w, 0) + 1
        keywords = sorted(word_freq.items(), key=lambda x: x[1], reverse=True)[:15]
        kw_list = [{'word': w, 'weight': round(c / max(keywords[0][1], 1), 4), 'rank': i+1}
                   for i, (w, c) in enumerate(keywords)] if keywords else []

        sents_info = [{'index': i, 'text': s, 'score': 1.0, 'position_weight': 1.0,
                       'final_score': 1.0, 'is_title': i==0, 'is_first_para': True,
                       'is_last_para': i==len(sentences)-1}
                      for i, s in enumerate(sentences)]
        return {
            'summary_text': ''.join(sentences),
            # 句子数不超过目标句数：全部入选，没有做 TextRank 排序，得分不具参考意义
            'ranked': False,
            'sentences': sents_info,
            'all_sentences': [dict(x, selected=True) for x in sents_info],
            'keywords': kw_list,
            'similarity_matrix': {'size': len(sentences), 'labels': [f'S{i+1}' for i in range(len(sentences))], 'data': [], 'edge_count': 0},
            'sentence_count': sentence_count,
            'total_sentences': len(sentences),
            'process_time_ms': 0,
        }


# ============================================================
#  CLI入口：支持JSON输入和文件输入两种模式
# ============================================================
def main():
    parser = argparse.ArgumentParser(description='改进TextRank新闻摘要算法')
    parser.add_argument('--json', type=str, help='JSON格式输入参数')
    parser.add_argument('--file', type=str, help='输入文件路径')
    parser.add_argument('--output', type=str, default=None, help='输出文件路径（默认stdout）')
    parser.add_argument('--stdin-json', action='store_true',
                        help='从标准输入读取 JSON 参数（Java/Rust 后端使用，避免命令行转义问题）')
    args = parser.parse_args()

    params = None
    if args.stdin_json:
        params = json.loads(sys.stdin.read())
    elif args.json:
        params = json.loads(args.json)

    if params is not None:
        text = params.get('text', '')
        sentence_count = params.get('sentence_count', 3)
        threshold = params.get('similarity_threshold', 0.10)
        damping = params.get('damping_factor', 0.85)
        title_w = params.get('title_weight', 1.5)
        first_w = params.get('first_para_weight', 1.3)
        last_w = params.get('last_para_weight', 1.1)
    elif args.file:
        with open(args.file, 'r', encoding='utf-8') as f:
            text = f.read()
        sentence_count = 3
        threshold = 0.10
        damping = 0.85
        title_w = 1.5
        first_w = 1.3
        last_w = 1.1
    else:
        # 从stdin读取
        text = sys.stdin.read()
        sentence_count = 3
        threshold = 0.10
        damping = 0.85
        title_w = 1.5
        first_w = 1.3
        last_w = 1.1

    if not text.strip():
        result = {'error': '输入文本不能为空'}
    else:
        # 创建算法实例并执行
        algo = ImprovedTextRank(
            similarity_threshold=threshold,
            damping_factor=damping,
            title_weight=title_w,
            first_para_weight=first_w,
            last_para_weight=last_w,
        )
        result = algo.generate_summary(text, sentence_count)

    output_json = json.dumps(result, ensure_ascii=False, indent=2)

    if args.output:
        with open(args.output, 'w', encoding='utf-8') as f:
            f.write(output_json)
    else:
        print(output_json)

    # 出错时返回非零退出码，调用方据此报错，而不是把错误当成摘要
    if 'error' in result:
        sys.exit(1)


if __name__ == '__main__':
    main()
