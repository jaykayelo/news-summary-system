package com.summary.service;

import com.summary.dto.PageRequest;
import com.summary.dto.SummaryRequestDTO;
import com.summary.dto.SummaryResponse;
import com.summary.entity.SummaryRecord;

/**
 * 摘要生成服务接口
 *
 * <p>对应论文§5.1.2~§5.1.4节：摘要生成核心流程
 * <p>对应论文§4.4节：改进TextRank算法实现
 */
public interface SummaryService {

    /**
     * 生成新闻摘要（核心方法）
     *
     * <p>完整流程：
     * <ol>
     *   <li>文本预处理（清洗、分句）</li>
     *   <li>jieba分词 + 停用词过滤</li>
     *   <li>TF-IDF向量化</li>
     *   <li>构建句子相似度图</li>
     *   <li>位置权重融合</li>
     *   <li>TextRank迭代排序</li>
     *   <li>提取Top-K句子并按原文顺序重排</li>
     * </ol>
     *
     * @param request 摘要请求（文本+参数）
     * @param userId  当前用户ID
     * @return 摘要结果（含可视化数据）
     */
    SummaryResponse generateSummary(SummaryRequestDTO request, Long userId);

    /**
     * 直接返回 Python 算法模块的原始 Map（包含 similarity_matrix、keywords 等完整数据）
     * 用于 Vue 前端 ECharts 可视化
     */
    java.util.Map<String, Object> generateSummaryRaw(SummaryRequestDTO request, Long userId);

    /**
     * 分页查询历史记录
     *
     * @param pageRequest 分页参数
     * @param userId      用户ID
     * @return 分页结果
     */
    PageResult<SummaryRecord> getHistory(PageRequest pageRequest, Long userId);

    /**
     * 根据ID获取摘要详情
     */
    SummaryRecord getRecordById(Long id, Long userId);

    /**
     * 删除摘要记录
     */
    boolean deleteRecord(Long id, Long userId);

    /**
     * 导出摘要为TXT格式
     */
    String exportToTxt(Long recordId);

    /**
     * 导出摘要为JSON格式
     */
    String exportToJson(Long recordId);

    /**
     * 通用分页结果封装
     */
    class PageResult<T> {
        private java.util.List<T> records;
        private long total;
        private int pageNum;
        private int pageSize;

        public PageResult(java.util.List<T> records, long total, int pageNum, int pageSize) {
            this.records = records; this.total = total; this.pageNum = pageNum; this.pageSize = pageSize;
        }
        public java.util.List<T> getRecords() { return records; }
        public long getTotal() { return total; }
        public int getPageNum() { return pageNum; }
        public int getPageSize() { return pageSize; }
    }
}
