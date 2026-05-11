package com.summary.dto;

import lombok.Data;

@Data
public class SummaryRequestDTO {
    private String title;
    private String text;
    private Integer sentenceCount = 3;
    private Double similarityThreshold = 0.10;
    private Double dampingFactor = 0.85;
    private Double titleWeight = 1.5;
    private Double firstParaWeight = 1.3;
    private Double lastParaWeight = 1.1;
    
    /** 新闻类别（时政/科技/财经/体育/娱乐） */
    private String category = "时政";
}
