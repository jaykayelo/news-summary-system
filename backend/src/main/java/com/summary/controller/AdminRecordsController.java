package com.summary.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.common.Result;
import com.summary.entity.SummaryRecord;
import com.summary.mapper.SummaryRecordMapper;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 摘要记录管理控制器（管理员）
 *
 * <p>对应论文§5.2.3节：摘要记录管理
 */
@RestController
@RequestMapping("/admin/records")
@Api(tags = "摘要记录管理接口（管理员）")
public class AdminRecordsController {

    @Autowired
    private SummaryRecordMapper recordMapper;

    /** 分页查询所有记录 */
    @GetMapping
    @ApiOperation("分页查询所有摘要记录")
    public Result<Page<SummaryRecord>> getPage(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "10") int pageSize,
            @RequestParam(required = false) String keyword) {

        Page<SummaryRecord> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<SummaryRecord> wrapper = new LambdaQueryWrapper<SummaryRecord>()
                .orderByDesc(SummaryRecord::getCreateTime);

        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w.like(SummaryRecord::getTitle, keyword)
                            .or().like(SummaryRecord::getOriginalText, keyword));
        }

        return Result.success(recordMapper.selectPage(page, wrapper));
    }

    /** 获取统计信息 */
    @GetMapping("/stats")
    @ApiOperation("获取系统统计数据")
    public Result<?> getStats() {
        long totalRecords = recordMapper.selectCount(new LambdaQueryWrapper<>());
        Map<String, Object> stats = new java.util.HashMap<>();
        stats.put("totalRecords", totalRecords);
        // 可扩展更多统计维度
        return Result.success(stats);
    }
}
