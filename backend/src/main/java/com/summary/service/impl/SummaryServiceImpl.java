package com.summary.service.impl;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.algorithm.TextrankProcessor;
import com.summary.dto.PageRequest;
import com.summary.dto.SummaryRequestDTO;
import com.summary.dto.SummaryResponse;
import com.summary.entity.SummaryRecord;
import com.summary.entity.History;
import com.summary.mapper.SummaryRecordMapper;
import com.summary.mapper.HistoryMapper;
import com.summary.service.SummaryService;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 摘要服务实现 - 核心业务逻辑
 *
 * <p>对应论文§5.1.2~§5.1.4节：摘要生成完整流程
 * <p>对应论文§4.4节：改进TextRank算法
 *
 * <h2>算法流程（论文§4.4.6 图4-3）：</h2>
 * <ol>
 *   <li>文本预处理（清洗、分句）</li>
 *   <li>jieba分词 + 停用词过滤</li>
 *   <li>TF-IDF向量化</li>
 *   <li>构建句子相似度图（阈值θ=0.1）</li>
 *   <li>位置权重融合（标题×1.5, 首段×1.3, 末段×1.1）</li>
 *   <li>TextRank迭代排序（d=0.85, ε=1e-4）</li>
 *   <li>提取Top-K句子并按原文顺序重排</li>
 * </ol>
 */
@Service
public class SummaryServiceImpl implements SummaryService {

    @Autowired
    private SummaryRecordMapper summaryRecordMapper;

    @Autowired
    private HistoryMapper historyMapper;

    @Autowired
    private TextrankProcessor textrankProcessor;

    // ---- 从配置文件读取算法默认参数（application.yml） ----

    @Value("${textrank.similarity-threshold:0.10}")
    private double defaultSimilarityThreshold;

    @Value("${textrank.damping-factor:0.85}")
    private double defaultDampingFactor;

    @Value("${textrank.title-weight:1.5}")
    private double defaultTitleWeight;

    @Value("${textrank.first-para-weight:1.3}")
    private double defaultFirstParaWeight;

    @Value("${textrank.last-para-weight:1.1}")
    private double defaultLastParaWeight;

    /**
     * 生成新闻摘要 - 核心方法
     */
    @Override
    public SummaryResponse generateSummary(SummaryRequestDTO request, Long userId) {
        long startTime = System.currentTimeMillis();

        // ---- 1. 参数合并（请求参数优先，未传则使用配置默认值） ----
        double threshold = request.getSimilarityThreshold() != null ?
                request.getSimilarityThreshold() : defaultSimilarityThreshold;
        double damping = request.getDampingFactor() != null ?
                request.getDampingFactor() : defaultDampingFactor;
        double titleW = request.getTitleWeight() != null ?
                request.getTitleWeight() : defaultTitleWeight;
        double firstW = request.getFirstParaWeight() != null ?
                request.getFirstParaWeight() : defaultFirstParaWeight;
        double lastW = request.getLastParaWeight() != null ?
                request.getLastParaWeight() : defaultLastParaWeight;
        int sentenceCount = request.getSentenceCount() != null ?
                request.getSentenceCount() : 3;

        // ---- 2. 调用Python TextRank算法模块 ----
        SummaryResponse response = textrankProcessor.process(
                request.getText(),
                sentenceCount,
                threshold,
                damping,
                titleW, firstW, lastW
        );

        // ---- 3. 计算处理耗时 ----
        long processTime = System.currentTimeMillis() - startTime;
        response.setProcessTime(processTime);

        // ---- 4. 构建统计信息 ----
        SummaryResponse.SummaryStats stats = new SummaryResponse.SummaryStats();
        stats.setOriginalLength(request.getText().length());
        stats.setSummaryLength(response.getSummaryText().length());
        stats.setTotalSentences(response.getSimilarityMatrix() != null ?
                response.getSimilarityMatrix().getSize() : 0);
        stats.setExtractedCount(sentenceCount);
        if (stats.getOriginalLength() > 0) {
            stats.setCompressionRatio(Math.round(
                    (double) stats.getSummaryLength() / stats.getOriginalLength() * 10000) / 100.0);
        }
        response.setStats(stats);

        // ---- 5. 持久化到数据库 ----
        // 🌟 防御性修复：当拦截器未覆盖当前路径时 userId 可能为 null，使用默认值 1L
        if (userId == null) {
            userId = 1L;
        }

        Map<String, Object> paramsMap = new HashMap<>();
        paramsMap.put("similarityThreshold", threshold);
        paramsMap.put("dampingFactor", damping);
        paramsMap.put("titleWeight", titleW);
        paramsMap.put("firstParaWeight", firstW);
        paramsMap.put("lastParaWeight", lastW);

        SummaryRecord record = new SummaryRecord();
        record.setUserId(userId);
        record.setTitle(request.getTitle());
        record.setOriginalText(request.getText());
        record.setOriginalLength(request.getText().length());
        record.setSummaryText(response.getSummaryText());
        record.setSummaryLength(response.getSummaryText().length());
        record.setSentenceCount(sentenceCount);
        record.setAlgorithmParams(JSON.toJSONString(paramsMap));
        record.setKeywords(String.join(",", response.getKeywords().stream()
                .map(k -> k.getWord()).toArray(String[]::new)));
        record.setProcessTime(processTime);
        record.setCompressionRatio(stats.getCompressionRatio());
        // 🌟 保存新闻类别
        record.setCategory(request.getCategory());

        summaryRecordMapper.insert(record);
        response.setRecordId(record.getId());

        // 🌟 同步写入 history 表（供历史记录页查询）
        try {
            History history = new History();
            history.setUserId(userId);
            history.setOriginalText(request.getText());
            history.setSummaryText(response.getSummaryText());
            history.setCompressionRatio(stats.getCompressionRatio());
            history.setCreateTime(LocalDateTime.now());
            history.setCategory(request.getCategory()); // 🌟 保存新闻类别
            historyMapper.insert(history);
            response.setHistoryId(history.getId()); // 🌟 返回历史记录ID（用于评分）
        } catch (Exception e) {
            // history 写入失败不影响主流程
            System.err.println("[History] 同步写入history表失败: " + e.getMessage());
        }

        return response;
    }

    /**
     * 直接返回 Python 算法模块的原始 Map（包含 similarity_matrix、keywords 等完整数据）
     */
    @Override
    public Map<String, Object> generateSummaryRaw(SummaryRequestDTO request, Long userId) {
        long startTime = System.currentTimeMillis();

        double threshold = request.getSimilarityThreshold() != null ?
                request.getSimilarityThreshold() : defaultSimilarityThreshold;
        double damping = request.getDampingFactor() != null ?
                request.getDampingFactor() : defaultDampingFactor;
        double titleW = request.getTitleWeight() != null ?
                request.getTitleWeight() : defaultTitleWeight;
        double firstW = request.getFirstParaWeight() != null ?
                request.getFirstParaWeight() : defaultFirstParaWeight;
        double lastW = request.getLastParaWeight() != null ?
                request.getLastParaWeight() : defaultLastParaWeight;
        int sentenceCount = request.getSentenceCount() != null ?
                request.getSentenceCount() : 3;

        SummaryResponse response = textrankProcessor.process(
                request.getText(), sentenceCount,
                threshold, damping, titleW, firstW, lastW
        );

        long processTime = System.currentTimeMillis() - startTime;

        // 将 SummaryResponse 转为 Map（JSON 序列化再反序列化，保留原始结构）
        Map<String, Object> raw = JSONObject.parseObject(
                JSONObject.toJSONString(response), Map.class);

        raw.put("processTime", processTime);
        raw.put("recordId", null);

        // 异步存数据库（此处省略，用同步方式简单记录）
        try {
            // 🌟 防御性修复：userId 为 null 时使用默认值
            if (userId == null) {
                userId = 1L;
            }
            Map<String, Object> paramsMap = new HashMap<>();
            paramsMap.put("similarityThreshold", threshold);
            paramsMap.put("dampingFactor", damping);
            paramsMap.put("titleWeight", titleW);
            paramsMap.put("firstParaWeight", firstW);
            paramsMap.put("lastParaWeight", lastW);

            SummaryRecord record = new SummaryRecord();
            record.setUserId(userId);
            record.setTitle(request.getTitle() != null ? request.getTitle() : "");
            record.setOriginalText(request.getText());
            record.setOriginalLength(request.getText().length());
            record.setSummaryText(response.getSummaryText());
            record.setSummaryLength(response.getSummaryText().length());
            record.setSentenceCount(sentenceCount);
            record.setAlgorithmParams(JSON.toJSONString(paramsMap));
            record.setKeywords(response.getKeywords().stream()
                    .map(k -> k.getWord())
                    .collect(java.util.stream.Collectors.joining(",")));
            record.setProcessTime(processTime);
            if (request.getText().length() > 0) {
                record.setCompressionRatio(Math.round(
                        (double) response.getSummaryText().length() / request.getText().length() * 10000) / 100.0);
            }
            summaryRecordMapper.insert(record);
            raw.put("recordId", record.getId());
        } catch (Exception e) {
            // 数据库存失败不影响返回给前端
        }

        return raw;
    }

    /**
     * 分页查询历史记录
     */
    @Override
    public SummaryService.PageResult<SummaryRecord> getHistory(PageRequest pageRequest, Long userId) {
        Page<SummaryRecord> page = new Page<>(pageRequest.getPageNum(), pageRequest.getPageSize());
        LambdaQueryWrapper<SummaryRecord> wrapper = new LambdaQueryWrapper<SummaryRecord>()
                .eq(SummaryRecord::getUserId, userId)
                .orderByDesc(SummaryRecord::getCreateTime);

        if (pageRequest.getKeyword() != null && !pageRequest.getKeyword().isEmpty()) {
            wrapper.and(w -> w.like(SummaryRecord::getTitle, pageRequest.getKeyword())
                            .or().like(SummaryRecord::getOriginalText, pageRequest.getKeyword()));
        }

        Page<SummaryRecord> result = summaryRecordMapper.selectPage(page, wrapper);
        return new SummaryService.PageResult<>(result.getRecords(), result.getTotal(),
                (int) result.getCurrent(), (int) result.getSize());
    }

    @Override
    public SummaryRecord getRecordById(Long id, Long userId) {
        return summaryRecordMapper.selectOne(
                new LambdaQueryWrapper<SummaryRecord>()
                        .eq(SummaryRecord::getId, id)
                        .eq(SummaryRecord::getUserId, userId)
        );
    }

    @Override
    public boolean deleteRecord(Long id, Long userId) {
        return summaryRecordMapper.deleteById(id) > 0;
    }

    @Override
    public String exportToTxt(Long recordId) {
        SummaryRecord record = summaryRecordMapper.selectById(recordId);
        if (record == null) throw new RuntimeException("记录不存在");
        StringBuilder sb = new StringBuilder();
        sb.append("=" .repeat(50)).append("\n");
        sb.append("新闻摘要导出").append("\n");
        sb.append("=" .repeat(50)).append("\n");
        if (record.getTitle() != null) {
            sb.append("标题：").append(record.getTitle()).append("\n");
        }
        sb.append("生成时间：").append(record.getCreateTime()).append("\n");
        sb.append("-" .repeat(50)).append("\n");
        sb.append("【原文】\n").append(record.getOriginalText()).append("\n\n");
        sb.append("【摘要】\n").append(record.getSummaryText()).append("\n");
        if (record.getKeywords() != null) {
            sb.append("\n【关键词】").append(record.getKeywords()).append("\n");
        }
        return sb.toString();
    }

    @Override
    public String exportToJson(Long recordId) {
        SummaryRecord record = summaryRecordMapper.selectById(recordId);
        if (record == null) throw new RuntimeException("记录不存在");
        return JSON.toJSONString(record, com.alibaba.fastjson2.JSONWriter.Feature.PrettyFormat);
    }
}
