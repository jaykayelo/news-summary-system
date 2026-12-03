package com.summary.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.summary.algorithm.AlgorithmException;
import com.summary.algorithm.TextrankProcessor;
import com.summary.common.NotFoundException;
import com.summary.dto.SummaryRequestDTO;
import com.summary.entity.SummaryRecord;
import com.summary.mapper.SummaryRecordMapper;
import com.summary.service.SummaryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 摘要服务实现（论文§4.4 改进 TextRank、§5.1.2~§5.1.5）
 *
 * <p>流程：参数整理 → 调用 Python 算法 → 统计 → 写入 t_summary_record（含完整算法输出）→ 返回。
 */
@Service
public class SummaryServiceImpl implements SummaryService {

    @Autowired
    private SummaryRecordMapper summaryRecordMapper;

    @Autowired
    private TextrankProcessor textrankProcessor;

    @Override
    public Map<String, Object> generate(SummaryRequestDTO req, Long userId) {
        long start = System.currentTimeMillis();
        String title = req.getTitle() == null ? "" : req.getTitle().trim();

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("text", req.getText());
        params.put("sentence_count", req.getSentenceCount());
        params.put("similarity_threshold", req.getSimilarityThreshold());
        params.put("damping_factor", req.getDampingFactor());
        params.put("title_weight", req.getTitleWeight());
        params.put("first_para_weight", req.getFirstParaWeight());
        params.put("last_para_weight", req.getLastParaWeight());

        Map<String, Object> result = textrankProcessor.process(params);
        long processTime = System.currentTimeMillis() - start;

        String summaryText = String.valueOf(result.get("summary_text"));
        if (summaryText.trim().isEmpty()) {
            throw new AlgorithmException("算法未能提取出摘要句");
        }
        int originalLength = req.getText().length();
        double ratio = Math.round((double) summaryText.length() / originalLength * 10000) / 100.0;

        Map<String, Object> algoParams = new LinkedHashMap<>(params);
        algoParams.remove("text");

        SummaryRecord record = new SummaryRecord();
        record.setUserId(userId);
        record.setTitle(title.isEmpty() ? autoTitle(req.getText()) : title);
        record.setOriginalText(req.getText());
        record.setOriginalLength(originalLength);
        record.setSummaryText(summaryText);
        record.setSummaryLength(summaryText.length());
        record.setSentenceCount(req.getSentenceCount());
        record.setAlgorithmParams(JSON.toJSONString(algoParams));
        record.setKeywords(keywordString(result.get("keywords")));
        record.setProcessTime(processTime);
        record.setCompressionRatio(ratio);
        record.setCategory(req.getCategory());
        record.setResultJson(JSON.toJSONString(result));
        summaryRecordMapper.insert(record);

        return toDetail(record, result);
    }

    @Override
    public PageResult<SummaryRecord> page(Long userId, int pageNum, int pageSize, String category, String keyword) {
        int size = Math.max(1, Math.min(pageSize, 100));
        LambdaQueryWrapper<SummaryRecord> w = new LambdaQueryWrapper<SummaryRecord>()
                .eq(SummaryRecord::getUserId, userId)
                // 列表不需要大字段
                .select(SummaryRecord.class, f -> !"result_json".equals(f.getColumn()))
                .orderByDesc(SummaryRecord::getCreateTime)
                .orderByDesc(SummaryRecord::getId);
        if (category != null && !category.isEmpty()) {
            w.eq(SummaryRecord::getCategory, category);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(SummaryRecord::getTitle, k).or()
                    .like(SummaryRecord::getOriginalText, k).or()
                    .like(SummaryRecord::getSummaryText, k));
        }
        Page<SummaryRecord> p = summaryRecordMapper.selectPage(new Page<>(Math.max(1, pageNum), size), w);
        return new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize());
    }

    @Override
    public SummaryRecord getOwned(Long id, Long userId) {
        SummaryRecord r = id == null ? null : summaryRecordMapper.selectOne(
                new LambdaQueryWrapper<SummaryRecord>()
                        .eq(SummaryRecord::getId, id)
                        .eq(SummaryRecord::getUserId, userId));
        if (r == null) throw new NotFoundException("记录不存在");
        return r;
    }

    @Override
    public Map<String, Object> detail(Long id, Long userId) {
        SummaryRecord r = getOwned(id, userId);
        Map<String, Object> result = r.getResultJson() == null ? null : JSON.parseObject(r.getResultJson());
        return toDetail(r, result);
    }

    @Override
    public void delete(Long id, Long userId) {
        getOwned(id, userId);
        summaryRecordMapper.deleteById(id);
    }

    @Override
    public void rate(Long id, Long userId, int score) {
        if (score < 1 || score > 5) throw new IllegalArgumentException("评分必须在1-5之间");
        SummaryRecord r = getOwned(id, userId);
        SummaryRecord upd = new SummaryRecord();
        upd.setId(r.getId());
        upd.setScore(score);
        summaryRecordMapper.updateById(upd);
    }

    @Override
    public String exportToTxt(Long id, Long userId) {
        SummaryRecord r = getOwned(id, userId);
        String line = "=".repeat(50) + "\n";
        StringBuilder sb = new StringBuilder(line).append("新闻摘要导出\n").append(line);
        if (r.getTitle() != null && !r.getTitle().isEmpty()) sb.append("标题：").append(r.getTitle()).append("\n");
        sb.append("生成时间：").append(r.getCreateTime()).append("\n");
        sb.append("-".repeat(50)).append("\n");
        sb.append("【原文】\n").append(r.getOriginalText()).append("\n\n");
        sb.append("【摘要】\n").append(r.getSummaryText()).append("\n");
        if (r.getKeywords() != null && !r.getKeywords().isEmpty()) {
            sb.append("\n【关键词】").append(r.getKeywords()).append("\n");
        }
        return sb.toString();
    }

    @Override
    public String exportToJson(Long id, Long userId) {
        return JSON.toJSONString(detail(id, userId), JSONWriter.Feature.PrettyFormat);
    }

    /**
     * 统一的详情结构（生成接口和详情接口返回同一形状，前端只需一套解析逻辑）
     *
     * <p>{@code result} 为空表示旧数据没有保存算法输出，前端显示「暂无数据」而不是随机图。
     */
    static Map<String, Object> toDetail(SummaryRecord r, Map<String, Object> result) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("recordId", r.getId());
        m.put("title", r.getTitle());
        m.put("category", r.getCategory());
        m.put("originalText", r.getOriginalText());
        m.put("summaryText", r.getSummaryText());
        m.put("score", r.getScore());
        m.put("createTime", r.getCreateTime());
        m.put("processTime", r.getProcessTime());
        m.put("algorithmParams", r.getAlgorithmParams() == null ? null : JSON.parseObject(r.getAlgorithmParams()));

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("originalLength", r.getOriginalLength());
        stats.put("summaryLength", r.getSummaryLength());
        stats.put("compressionRatio", r.getCompressionRatio());
        stats.put("extractedCount", r.getSentenceCount());
        stats.put("totalSentences", result == null ? null : result.get("total_sentences"));
        stats.put("iterations", result == null ? null : result.get("iterations"));
        m.put("stats", stats);

        m.put("hasVisualization", result != null);
        m.put("ranked", result == null ? null : result.get("ranked"));
        m.put("sentences", result == null ? null : result.get("sentences"));
        m.put("all_sentences", result == null ? null : result.get("all_sentences"));
        m.put("keywords", result == null ? null : result.get("keywords"));
        m.put("similarityMatrix", result == null ? null : result.get("similarity_matrix"));
        return m;
    }

    static String keywordString(Object keywords) {
        if (!(keywords instanceof List)) return "";
        JSONArray arr = JSONArray.from(keywords);
        return arr.stream()
                .map(o -> o instanceof Map ? String.valueOf(((Map<?, ?>) o).get("word")) : String.valueOf(o))
                .filter(s -> s != null && !s.isEmpty() && !"null".equals(s))
                .limit(20)
                .collect(Collectors.joining(","));
    }

    /** 无标题时取正文首句（最多30字） */
    static String autoTitle(String text) {
        String t = text.trim().split("[。！？!?\\n]", 2)[0].trim();
        return t.length() > 30 ? t.substring(0, 30) + "…" : t;
    }
}
