package com.summary.dto;

import lombok.Data;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 摘要生成响应DTO
 *
 * <p>对应论文§5.1.4节：结果展示页面数据
 * <p>包含摘要文本、关键词、相似度矩阵等可视化所需数据
 */
@Data
public class SummaryResponse implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 记录ID（t_summary_record） */
    private Long recordId;

    /** 历史记录ID（history表，用于评分） */
    private Integer historyId;

    /** 原始新闻文本 */
    private String originalText;

    /** 生成的摘要文本（按原文顺序排列的Top-K句子） */
    private String summaryText;

    /** 提取的关键句列表（含位置、权重信息） */
    private List<SentenceInfo> sentences;

    /** 关键词列表（按权重排序） */
    private List<KeywordInfo> keywords;

    /** 句子相似度矩阵（用于ECharts热力图渲染） */
    public SimilarityMatrix similarityMatrix;

    /** 算法参数快照 */
    private AlgorithmParams params;

    /** 处理耗时（毫秒） */
    private Long processTime;

    /** 统计信息 */
    private SummaryStats stats;

    // ==================== 内部数据类 ====================

    /**
     * 句子信息（对应论文§4.4.6 排序后的关键句）
     */
    @Data
    public static class SentenceInfo implements Serializable {
        /** 句子在原文中的索引（从0开始） */
        private Integer index;
        /** 句子文本内容 */
        private String text;
        /** TextRank权重得分 */
        private Double score;
        /** 位置权重乘数 */
        private Double positionWeight;
        /** 最终综合得分 */
        private Double finalScore;
        /** 是否为标题/首句 */
        private Boolean isTitle;
        /** 是否在首段 */
        private Boolean isFirstPara;
        /** 是否在末段 */
        private Boolean isLastPara;
    }

    /**
     * 关键词信息（用于词云和关键词列表）
     */
    @Data
    public static class KeywordInfo implements Serializable {
        /** 关键词 */
        private String word;
        /** TF-IDF权重值 */
        private Double weight;
        /** 排名 */
        private Integer rank;
    }

    /**
     * 相似度矩阵（用于ECharts热力图，论文§5.1.4 图5-3）
     */
    @Data
    public static class SimilarityMatrix implements Serializable {
        /** 矩阵维度（句子数×句子数） */
        private Integer size;
        /** 句子标签列表 */
        private List<String> labels;
        /** 二维数组：matrix[i][j] = 句子i与j的余弦相似度 */
        private double[][] data;
        /** 阈值过滤后的边数 */
        private Integer edgeCount;
    }

    /**
     * 算法参数快照
     */
    @Data
    public static class AlgorithmParams implements Serializable {
        private Double similarityThreshold;
        private Double dampingFactor;
        private Double titleWeight;
        private Double firstParaWeight;
        private Double lastParaWeight;
        private Integer sentenceCount;
    }

    /**
     * 摘要统计信息
     */
    @Data
    public static class SummaryStats implements Serializable {
        /** 原文字数 */
        private Integer originalLength;
        /** 摘要字数 */
        private Integer summaryLength;
        /** 总句子数 */
        private Integer totalSentences;
        /** 提取句子数 */
        private Integer extractedCount;
        /** 压缩率(%) */
        private Double compressionRatio;
    }
}
