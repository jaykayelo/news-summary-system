package com.summary.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

/**
 * 摘要生成请求DTO
 *
 * <p>对应论文§5.1.2节：新闻输入与参数设置
 * <p>对应论文§4.4节：算法参数配置
 */
@Data
public class SummaryRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 新闻标题（可选） */
    private String title;

    /**
     * 原始新闻文本内容
     * 约束：50-10000字（论文§6.3节测试数据范围）
     */
    @NotBlank(message = "新闻内容不能为空")
    @Size(min = 50, max = 10000, message = "文本长度应在50-10000字之间")
    private String text;

    /**
     * 提取句子数量
     * 可选值：2（精简）、3（标准）、5（详细）
     * 对应论文§6.3.3 表6-5
     */
    @Min(value = 2, message = "最少提取2句")
    @Max(value = 10, message = "最多提取10句")
    private Integer sentenceCount = 3;

    // ---- 以下为高级算法参数（可选，不传则使用默认值） ----

    /** 相似度阈值θ，默认0.1（论文§4.4.2） */
    private Double similarityThreshold;

    /** 阻尼系数d，默认0.85（论文§4.4.4） */
    private Double dampingFactor;

    /** 标题句权重，默认1.5（论文§4.4.1） */
    private Double titleWeight;

    /** 首段句权重，默认1.3（论文§4.4.1） */
    private Double firstParaWeight;

    /** 末段句权重，默认1.1（论文§4.4.1） */
    private Double lastParaWeight;

    /** 新闻类别（时政/科技/财经/体育/娱乐） */
    private String category;
}
