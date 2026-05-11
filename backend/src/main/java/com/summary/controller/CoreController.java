package com.summary.controller;

import com.summary.common.Result;
import com.summary.dto.SummaryRequestDTO;
import com.summary.entity.History;
import com.summary.entity.SummaryRecord;
import com.summary.service.AlgorithmInteractionService;
import com.summary.service.SummaryService;
import com.summary.mapper.HistoryMapper;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * Vue 前端专用摘要控制器
 *
 * <p>对应论文§5.1.2~§5.1.5节
 *
 * <h2>接口列表：</h2>
 * <table>
 *   <tr><th>方法</th><th>路径</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/core/summarize</td><td>生成摘要</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/core")
@Api(tags = "Vue前端-核心摘要接口")
public class CoreController {

    @Autowired
    private AlgorithmInteractionService algorithmInteractionService;
    
    @Autowired
    private SummaryService summaryService;

    @Autowired
    private HistoryMapper historyMapper;  // 🌟 新增：注入 HistoryMapper

    /**
     * 接收 Vue 前端传来的摘要请求，对齐论文§4.4节参数
     * 直接返回 Python 算法模块的原始 Map（包含 similarity_matrix、keywords 等完整数据）
     */
    @PostMapping("/summarize")
    @ApiOperation("Vue前端-生成摘要")
    public Result<Map<String, Object>> summarize(
            @Validated @RequestBody SummaryRequestDTO request,
            HttpServletRequest httpRequest) {
        // 1. 调用 Python 微服务拿到最原始的数据
        Map<String, Object> pythonData = algorithmInteractionService.fetchSummaryFromPython(request);

        // 2. 🌟 核心新增：把结果保存到数据库（异步，不阻塞返回）
        try {
            saveToHistory(request.getText(), pythonData, httpRequest);
        } catch (Exception e) {
            // 存库失败不影响返回结果，只记录日志
            System.err.println("⚠️ 历史记录保存失败: " + e.getMessage());
        }

        // 3. 原汁原味返回给前端
        return Result.success(pythonData);
    }
    
    /**
     * 🌟 保存摘要生成结果到历史记录表
     *
     * @param originalText 用户输入的原文
     * @param pythonData Python 算法返回的完整数据
     * @param request HTTP请求（用于获取当前用户ID）
     */
    private void saveToHistory(String originalText, Map<String, Object> pythonData, HttpServletRequest request) {
        // 从 JWT 拦截器获取当前用户ID
        Long userId = (Long) request.getAttribute("currentUserId");
        if (userId == null) {
            System.err.println("⚠️ 无法获取用户ID，历史记录保存跳过");
            return;
        }

        // 提取摘要文本
        String summaryText = (String) pythonData.get("summaryText");
        if (summaryText == null) {
            summaryText = (String) pythonData.get("summary_text");
        }
        
        // 提取句子列表（用于计算压缩率等，可选）
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sentences = (List<Map<String, Object>>) pythonData.get("sentences");
        
        // 计算压缩率
        double compressionRatio = 0.0;
        if (summaryText != null && originalText != null && !originalText.isEmpty()) {
            compressionRatio = (double) summaryText.length() / originalText.length() * 100;
        }
        
        // 构造 History 实体
        History record = new History();
        record.setUserId(userId);  // 🌟 必须设置用户ID
        record.setOriginalText(originalText);
        record.setSummaryText(summaryText);
        record.setCompressionRatio(Math.round(compressionRatio * 10) / 10.0); // 保留一位小数
        
        // 保存完整结果 JSON（用于后续可能的详情查看）
        // 如果你的实体有 resultJson 字段，可以开启下面这行
        // record.setResultJson(JSON.toJSONString(pythonData));
        
        // 设置创建时间（如果数据库有自动填充可省略）
        record.setCreateTime(LocalDateTime.now());
        
        // 调用 Mapper 插入（MyBatis-Plus 的 insert 方法）
        historyMapper.insert(record);
    }
}
