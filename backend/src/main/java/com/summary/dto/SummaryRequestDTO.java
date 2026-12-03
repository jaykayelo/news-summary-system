package com.summary.dto;

import lombok.Data;

import javax.validation.constraints.*;

/**
 * 摘要生成请求（前后端规则一致：正文 50–10000 字）
 */
@Data
public class SummaryRequestDTO {

    /** 新闻标题：网址抓取得到的标题、文件名或用户输入；可为空 */
    @Size(max = 300, message = "标题不能超过300字")
    private String title;

    @NotBlank(message = "新闻正文不能为空")
    @Size(min = 50, max = 10000, message = "新闻正文需在50到10000字之间")
    private String text;

    @Min(value = 1, message = "提取句数至少为1") @Max(value = 10, message = "提取句数最多为10")
    private Integer sentenceCount = 3;

    @DecimalMin("0.0") @DecimalMax("1.0")
    private Double similarityThreshold = 0.10;

    @DecimalMin("0.5") @DecimalMax("0.99")
    private Double dampingFactor = 0.85;

    @DecimalMin("1.0") @DecimalMax("3.0")
    private Double titleWeight = 1.5;

    @DecimalMin("1.0") @DecimalMax("3.0")
    private Double firstParaWeight = 1.3;

    @DecimalMin("1.0") @DecimalMax("3.0")
    private Double lastParaWeight = 1.1;

    /** 新闻类别（时政/科技/财经/体育/娱乐） */
    @Size(max = 50)
    private String category = "时政";
}
