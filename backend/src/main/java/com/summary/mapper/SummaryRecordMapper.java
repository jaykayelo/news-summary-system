package com.summary.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.entity.SummaryRecord;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 摘要记录Mapper接口
 *
 * <p>对应论文 表4-2：摘要生成记录表（t_summary_record）
 */
public interface SummaryRecordMapper extends BaseMapper<SummaryRecord> {

    /**
     * 分页查询用户的摘要记录（按创建时间倒序）
     */
    Page<SummaryRecord> selectPageByUserId(Page<SummaryRecord> page, @Param("userId") Long userId);

    /**
     * 统计用户总生成次数
     */
    int countByUserId(@Param("userId") Long userId);

    // ========== 🌟 欢迎页统计数据 ==========

    /**
     * 统计累计生成摘要总数
     */
    @Select("SELECT COUNT(*) FROM t_summary_record")
    Integer getTotalCount();

    /**
     * 统计累计处理的原文总字数（NULL 时返回 0）
     */
    @Select("SELECT IFNULL(SUM(original_length), 0) FROM t_summary_record")
    Integer getTotalWords();

    /**
     * 统计系统运行天数（从第一条记录到现在的天数）
     */
    @Select("SELECT DATEDIFF(NOW(), MIN(create_time)) FROM t_summary_record")
    Integer getRunningDays();

    /**
     * 统计平均压缩率（0-1 的小数，前端展示时乘以 100%）
     */
    @Select("SELECT IFNULL(AVG(compression_ratio), 0) FROM t_summary_record")
    Double getAvgCompressionRatio();

    /**
     * 统计昨日新增摘要数
     */
    @Select("SELECT COUNT(*) FROM t_summary_record WHERE DATE(create_time) = CURDATE() - INTERVAL 1 DAY")
    Integer getYesterdayCount();
}
