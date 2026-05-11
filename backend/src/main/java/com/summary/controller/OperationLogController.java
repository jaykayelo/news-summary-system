package com.summary.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.common.Result;
import com.summary.entity.OperationLog;
import com.summary.service.OperationLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

/**
 * 操作日志管理接口
 */
@RestController
@RequestMapping("/operation-log")
public class OperationLogController {

    @Autowired
    private OperationLogService operationLogService;

    /**
     * 分页查询操作日志
     */
    @GetMapping("/page")
    public Result<Page<OperationLog>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "20") Integer pageSize,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDateTime endDate) {

        Page<OperationLog> page = new Page<>(pageNum, pageSize);
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<>();

        if (action != null && !action.isEmpty()) {
            wrapper.eq(OperationLog::getAction, action);
        }
        if (startDate != null) {
            wrapper.ge(OperationLog::getCreateTime, startDate);
        }
        if (endDate != null) {
            // 结束时间加一天，包含当天
            wrapper.le(OperationLog::getCreateTime, endDate.plusDays(1));
        }

        wrapper.orderByDesc(OperationLog::getCreateTime);
        Page<OperationLog> result = operationLogService.page(page, wrapper);
        return Result.success("查询成功", result);
    }

    /**
     * 清空日志（仅保留最近30天）
     */
    @DeleteMapping("/clean")
    public Result<String> clean() {
        // 删除30天前的日志
        LambdaQueryWrapper<OperationLog> wrapper = new LambdaQueryWrapper<>();
        wrapper.lt(OperationLog::getCreateTime, LocalDateTime.now().minusDays(30));
        operationLogService.remove(wrapper);
        return Result.success("已清理30天前的日志", null);
    }
}
