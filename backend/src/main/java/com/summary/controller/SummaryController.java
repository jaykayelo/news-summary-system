package com.summary.controller;

import com.summary.common.AuthContext;
import com.summary.common.Result;
import com.summary.dto.SummaryRequestDTO;
import com.summary.entity.SummaryRecord;
import com.summary.mapper.SummaryRecordMapper;
import com.summary.service.SummaryService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

/**
 * 摘要生成控制器（论文§5.1.2~§5.1.5、§5.3）
 *
 * <ul>
 *   <li>POST /summary/generate     生成摘要（入库并返回可视化数据）</li>
 *   <li>GET  /summary/{id}         详情（真实保存的句子得分、关键词、相似度矩阵）</li>
 *   <li>DELETE /summary/{id}       删除</li>
 *   <li>GET  /summary/{id}/export/txt|json  导出</li>
 *   <li>GET  /summary/stats        欢迎页统计</li>
 * </ul>
 * 历史列表与评分在 {@link HistoryController}，两者读写同一张表。
 */
@RestController
@RequestMapping("/summary")
@Api(tags = "摘要生成接口")
public class SummaryController {

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private SummaryRecordMapper summaryRecordMapper;

    @Autowired
    private com.summary.mapper.UserMapper userMapper;

    @PostMapping("/generate")
    @ApiOperation("生成新闻摘要")
    public Result<Map<String, Object>> generate(@Validated @RequestBody SummaryRequestDTO request,
                                                HttpServletRequest http) {
        return Result.success("摘要生成成功", summaryService.generate(request, AuthContext.userId(http)));
    }

    @GetMapping("/history")
    @ApiOperation("获取历史记录（同 /history/page）")
    public Result<SummaryService.PageResult<SummaryRecord>> history(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword,
            HttpServletRequest http) {
        return Result.success(summaryService.page(AuthContext.userId(http), pageNum, pageSize, null, keyword));
    }

    @GetMapping("/{id}")
    @ApiOperation("获取摘要详情")
    public Result<Map<String, Object>> detail(@PathVariable Long id, HttpServletRequest http) {
        return Result.success(summaryService.detail(id, AuthContext.userId(http)));
    }

    @DeleteMapping("/{id}")
    @ApiOperation("删除摘要记录")
    public Result<?> delete(@PathVariable Long id, HttpServletRequest http) {
        summaryService.delete(id, AuthContext.userId(http));
        return Result.success("删除成功", null);
    }

    @GetMapping("/{id}/export/txt")
    @ApiOperation("导出TXT格式")
    public Result<String> exportTxt(@PathVariable Long id, HttpServletRequest http) {
        return Result.success(summaryService.exportToTxt(id, AuthContext.userId(http)));
    }

    @GetMapping("/{id}/export/json")
    @ApiOperation("导出JSON格式")
    public Result<String> exportJson(@PathVariable Long id, HttpServletRequest http) {
        return Result.success(summaryService.exportToJson(id, AuthContext.userId(http)));
    }

    /** 欢迎页统计（全站汇总，不含个人内容） */
    @GetMapping("/stats")
    @ApiOperation("获取欢迎页统计数据")
    public Result<Map<String, Object>> stats() {
        Map<String, Object> stats = new HashMap<>();
        Integer total = summaryRecordMapper.getTotalCount();
        Integer words = summaryRecordMapper.getTotalWords();
        Integer days = summaryRecordMapper.getRunningDays();
        Double avg = summaryRecordMapper.getAvgCompressionRatio();
        stats.put("totalCount", total == null ? 0 : total);
        stats.put("totalWords", words == null ? 0 : words);
        stats.put("runningDays", (days == null || days == 0) ? 1 : days);
        stats.put("avgRatio", String.format("%.2f", avg == null ? 0.0 : avg));
        Integer y = summaryRecordMapper.getYesterdayCount();
        stats.put("yesterdayCount", y == null ? 0 : y);
        stats.put("userCount", userMapper.selectCount(null));
        return Result.success(stats);
    }
}
