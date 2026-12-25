package com.summary.controller;

import com.summary.common.AuthContext;
import com.summary.common.Result;
import com.summary.entity.SummaryRecord;
import com.summary.service.SummaryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * 历史记录接口（HistoryRecords.vue）
 *
 * <p>与摘要生成共用 t_summary_record，只能看到、删除、评分自己的记录；
 * 访问他人记录一律返回「记录不存在」。
 */
@RestController
@RequestMapping("/history")
public class HistoryController {

    @Autowired
    private SummaryService summaryService;

    @GetMapping("/page")
    public Result<SummaryService.PageResult<SummaryRecord>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            HttpServletRequest http) {
        return Result.success(summaryService.page(AuthContext.userId(http), pageNum, pageSize, category, keyword));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id, HttpServletRequest http) {
        return Result.success(summaryService.detail(id, AuthContext.userId(http)));
    }

    @DeleteMapping("/{id}")
    public Result<?> delete(@PathVariable Long id, HttpServletRequest http) {
        summaryService.delete(id, AuthContext.userId(http));
        return Result.success("删除成功", null);
    }

    /** 评分：PUT /history/score?id=123&score=5（id 为摘要记录ID） */
    @PutMapping("/score")
    public Result<?> score(@RequestParam Long id, @RequestParam Integer score, HttpServletRequest http) {
        if (score == null || score < 1 || score > 5) return Result.badRequest("评分必须在1-5之间");
        summaryService.rate(id, AuthContext.userId(http), score);
        return Result.success("评分成功", null);
    }
}
