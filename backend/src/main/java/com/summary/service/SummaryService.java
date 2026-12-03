package com.summary.service;

import com.summary.dto.SummaryRequestDTO;
import com.summary.entity.SummaryRecord;

import java.util.List;
import java.util.Map;

/**
 * 摘要服务（论文§5.1.2~§5.1.5）
 *
 * <p>唯一的生成与历史路径：生成结果写入 t_summary_record（含算法完整输出 result_json），
 * 历史列表、详情回放、评分、导出都基于这张表，并且只能操作自己的记录。
 */
public interface SummaryService {

    /** 生成摘要并入库；算法失败抛 AlgorithmException，不写库 */
    Map<String, Object> generate(SummaryRequestDTO request, Long userId);

    /** 当前用户的历史记录分页（category、keyword 可空） */
    PageResult<SummaryRecord> page(Long userId, int pageNum, int pageSize, String category, String keyword);

    /** 自己的记录；不存在或属于他人都抛 NotFoundException */
    SummaryRecord getOwned(Long id, Long userId);

    /** 详情：记录字段 + 生成时保存的算法输出（句子得分、关键词、相似度矩阵） */
    Map<String, Object> detail(Long id, Long userId);

    void delete(Long id, Long userId);

    void rate(Long id, Long userId, int score);

    String exportToTxt(Long id, Long userId);

    String exportToJson(Long id, Long userId);

    class PageResult<T> {
        private final List<T> records;
        private final long total;
        private final long current;
        private final long size;

        public PageResult(List<T> records, long total, long current, long size) {
            this.records = records; this.total = total; this.current = current; this.size = size;
        }
        public List<T> getRecords() { return records; }
        public long getTotal() { return total; }
        public long getCurrent() { return current; }
        public long getSize() { return size; }
        /** 兼容旧字段名 */
        public long getPageNum() { return current; }
        public long getPageSize() { return size; }
    }
}
