package com.summary.controller;

import com.summary.common.Result;
import com.summary.dto.PageRequest;
import com.summary.dto.SummaryRequestDTO;
import com.summary.dto.SummaryResponse;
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
 * 摘要生成控制器
 *
 * <p>对应论文§5.1.2~§5.1.5节：核心功能接口
 * <p>对应论文§5.3节：RESTful API设计
 *
 * <h2>接口列表：</h2>
 * <table>
 *   <tr><th>方法</th><th>路径</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/summary/generate</td><td>生成摘要</td></tr>
 *   <tr><td>GET</td><td>/summary/history</td><td>历史记录分页</td></tr>
 *   <tr><td>GET</td><td>/summary/{id}</td><td>摘要详情</td></tr>
 *   <tr><td>DELETE</td><td>/summary/{id}</td><td>删除记录</td></tr>
 *   <tr><td>GET</td><td>/summary/{id}/export/txt</td><td>导出TXT</td></tr>
 *   <tr><td>GET</td><td>/summary/{id}/export/json</td><td>导出JSON</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/summary")
@Api(tags = "摘要生成接口")
public class SummaryController {

    @Autowired
    private SummaryService summaryService;

    @Autowired
    private SummaryRecordMapper summaryRecordMapper;

    /**
     * 生成新闻摘要 - 核心接口
     *
     * <p>对应论文§5.1.2：新闻输入与参数设置
     * <p>对应论文§4.4节：改进TextRank算法完整流程
     *
     * <h3>请求参数（SummaryRequestDTO）：</h3>
     * <ul>
     *   <li>text (必填): 新闻文本，50-10000字</li>
     *   <li>sentenceCount: 提取句数，默认3（可选2/3/5）</li>
     *   <li>similarityThreshold: 相似度阈值θ，默认0.1</li>
     *   <li>dampingFactor: 阻尼系数d，默认0.85</li>
     *   <li>titleWeight/firstParaWeight/lastParaWeight: 位置权重</li>
     * </ul>
     *
     * <h3>响应数据（SummaryResponse）：</h3>
     * <ul>
     *   <li>summaryText: 生成的摘要文本</li>
     *   <li>sentences: 关键句列表（含权重、位置信息）</li>
     *   <li>keywords: 关键词列表（用于词云）</li>
     *   <li>similarityMatrix: 相似度矩阵（用于热力图）</li>
     * </ul>
     */
    @PostMapping("/generate")
    @ApiOperation("生成新闻摘要")
    public Result<SummaryResponse> generate(
            @Validated @RequestBody SummaryRequestDTO request,
            HttpServletRequest httpRequest) {
        try {
            Long userId = (Long) httpRequest.getAttribute("currentUserId");
            SummaryResponse response = summaryService.generateSummary(request, userId);
            return Result.success("摘要生成成功", response);
        } catch (RuntimeException e) {
            return Result.error("摘要生成失败：" + e.getMessage());
        }
    }

    /**
     * 获取历史记录（分页）
     *
     * <p>对应论文§5.1.5：历史记录查询功能
     */
    @GetMapping("/history")
    @ApiOperation("获取历史记录")
    public Result<SummaryService.PageResult<SummaryRecord>> getHistory(
            PageRequest pageRequest,
            HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        SummaryService.PageResult<SummaryRecord> result = summaryService.getHistory(pageRequest, userId);
        return Result.success(result);
    }

    /**
     * 获取摘要详情
     */
    @GetMapping("/{id}")
    @ApiOperation("获取摘要详情")
    public Result<SummaryRecord> getDetail(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        SummaryRecord record = summaryService.getRecordById(id, userId);
        if (record == null) return Result.notFound("记录不存在");
        return Result.success(record);
    }

    /**
     * 删除摘要记录
     */
    @DeleteMapping("/{id}")
    @ApiOperation("删除摘要记录")
    public Result<?> delete(@PathVariable Long id, HttpServletRequest request) {
        Long userId = (Long) request.getAttribute("currentUserId");
        boolean ok = summaryService.deleteRecord(id, userId);
        return ok ? Result.success("删除成功") : Result.error("删除失败");
    }

    /**
     * 导出为TXT格式
     *
     * <p>对应论文§5.1.5：摘要导出功能
     */
    @GetMapping("/{id}/export/txt")
    @ApiOperation("导出TXT格式")
    public Result<String> exportTxt(@PathVariable Long id) {
        try {
            String content = summaryService.exportToTxt(id);
            return Result.success(content);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 导出为JSON格式
     */
    @GetMapping("/{id}/export/json")
    @ApiOperation("导出JSON格式")
    public Result<String> exportJson(@PathVariable Long id) {
        try {
            String content = summaryService.exportToJson(id);
            return Result.success(content);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取欢迎页统计数据
     *
     * <p>对应论文§5.1.1：欢迎页系统概况展示
     *
     * <h3>返回数据：</h3>
     * <ul>
     *   <li>totalCount: 累计生成摘要总数</li>
     *   <li>totalWords: 累计处理字数</li>
     *   <li>runningDays: 系统运行天数（从首条记录起）</li>
     *   <li>avgRatio: 平均压缩率（百分比字符串，如 "45.23"）</li>
     * </ul>
     */
    @GetMapping("/stats")
    @ApiOperation("获取欢迎页统计数据")
    public Result<Map<String, Object>> getSystemStats() {
        Map<String, Object> stats = new HashMap<>();

        int totalCount = summaryRecordMapper.getTotalCount();
        int totalWords = summaryRecordMapper.getTotalWords();
        Integer days = summaryRecordMapper.getRunningDays();
        Double avgRatio = summaryRecordMapper.getAvgCompressionRatio();

        stats.put("totalCount", totalCount);
        stats.put("totalWords", totalWords);
        // 如果数据库刚建还没数据，天数默认显示 1
        stats.put("runningDays", (days == null || days == 0) ? 1 : days);
        // 平均压缩率保留两位小数（前端展示时拼上 %）
        stats.put("avgRatio", String.format("%.2f", avgRatio));
        // 昨日新增摘要数
        stats.put("yesterdayCount", summaryRecordMapper.getYesterdayCount());

        return Result.success(stats);
    }
}
