package com.summary.algorithm;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.summary.dto.SummaryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * TextRank算法处理器
 *
 * <p>Java后端与Python算法模块之间的桥梁
 * <p>通过Runtime.exec()调用Python脚本执行改进TextRank算法
 *
 * <p>对应论文§4.4节：算法核心实现
 * <p>对应论文§5.4节：算法模块集成
 *
 * <h2>调用流程：</h2>
 * <ol>
 *   <li>Java接收前端请求参数</li>
 *   <li>将文本和参数写入临时JSON文件或通过命令行传递</li>
 *   <li>调用Python脚本执行TextRank算法</li>
 *   <li>读取Python标准输出的JSON结果</li>
 *   <li>解析为SummaryResponse返回给Controller</li>
 * </ol>
 */
@Component
public class TextrankProcessor {

    private static final Logger logger = LoggerFactory.getLogger(TextrankProcessor.class);

    /** Python解释器路径（可配置） */
    private String pythonCommand = "python";

    /** Python算法脚本路径（相对于项目根目录） */
    private String scriptPath = "algorithm/textrank_algorithm.py";

    /**
     * 执行TextRank摘要生成
     *
     * @param text                原始新闻文本
     * @param sentenceCount       提取句子数（2/3/5）
     * @param similarityThreshold 相似度阈值θ
     * @param dampingFactor       阻尼系数d
     * @param titleWeight         标题句权重
     * @param firstParaWeight     首段句权重
     * @param lastParaWeight      末段句权重
     * @return 摘要结果
     */
    public SummaryResponse process(String text, int sentenceCount,
                                    double similarityThreshold, double dampingFactor,
                                    double titleWeight, double firstParaWeight,
                                    double lastParaWeight) {
        try {
            // ---- 构建输入JSON ----
            JSONObject input = new JSONObject();
            input.put("text", text);
            input.put("sentence_count", sentenceCount);
            input.put("similarity_threshold", similarityThreshold);
            input.put("damping_factor", dampingFactor);
            input.put("title_weight", titleWeight);
            input.put("first_para_weight", firstParaWeight);
            input.put("last_para_weight", lastParaWeight);

            String inputJson = input.toJSONString();
            logger.info("[TextRank] 开始处理，文本长度: {}字, 句子数: {}", text.length(), sentenceCount);

            // ---- 调用Python脚本 ----
            // 🌟 核心修复：在 Windows 下，必须对双引号进行转义，否则传过去引号会丢失
            String escapedJson = inputJson.replace("\"", "\\\"");
            ProcessBuilder pb = new ProcessBuilder(
                    pythonCommand, scriptPath,
                    "--json", "\"" + escapedJson + "\""
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();

            // ---- 读取输出 ----
            // 🌟 明确指定 UTF-8 编码读取，避免乱码
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append("\n");
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                logger.error("[TextRank] Python脚本执行失败，退出码: {}, 输出: {}", exitCode, output.toString());
                throw new RuntimeException("算法执行失败: " + output.toString());
            }

            // ---- 解析结果JSON ----
            String resultStr = output.toString().trim();
            logger.debug("[TextRank] 算法输出: {}", resultStr.substring(0, Math.min(500, resultStr.length())));

            JSONObject root = parseResult(resultStr);
            SummaryResponse response = convertToResponse(root);
            
            // 🌟 回填原始文本（Python 不返回 originalText，需要从传入参数回填）
            response.setOriginalText(text);
            
            return response;

        } catch (Exception e) {
            logger.error("[TextRank] 算法执行异常", e);
            // 降级处理：返回基于规则的基础结果
            return fallbackResult(text, sentenceCount);
        }
    }

    /**
     * 解析Python脚本的JSON输出为SummaryResponse
     */
    private JSONObject parseResult(String result) {
        if (result == null || result.trim().isEmpty()) {
            throw new RuntimeException("算法输出内容为空");
        }
        try {
            // 🌟 强力扫描：利用正则定位第一个 { 和最后一个 }
            // 这样可以彻底过滤掉前面的 SyntaxWarning 和路径警告
            java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("\\{.*\\}", java.util.regex.Pattern.DOTALL);
            java.util.regex.Matcher matcher = pattern.matcher(result);
            if (matcher.find()) {
                String jsonBody = matcher.group();
                return JSON.parseObject(jsonBody);
            } else {
                // 如果没找到，打印出原始输出，帮咱们调试
                System.err.println("未找到JSON块，Python原始输出: " + result);
                throw new RuntimeException("Python返回格式非法");
            }
        } catch (Exception e) {
            throw new RuntimeException("解析JSON失败: " + e.getMessage());
        }
    }

    /**
     * 将JSONObject转换为SummaryResponse
     */
    private SummaryResponse convertToResponse(JSONObject root) {
        SummaryResponse response = new SummaryResponse();

        response.setSummaryText(root.getString("summary_text"));

        // 解析关键句列表
        JSONArray sentencesArr = root.getJSONArray("sentences");
        List<SummaryResponse.SentenceInfo> sentences = new ArrayList<>();
        if (sentencesArr != null) {
            for (int i = 0; i < sentencesArr.size(); i++) {
                JSONObject sObj = sentencesArr.getJSONObject(i);
                SummaryResponse.SentenceInfo info = new SummaryResponse.SentenceInfo();
                info.setIndex(sObj.getInteger("index"));
                info.setText(sObj.getString("text"));
                info.setScore(sObj.getDouble("score"));
                info.setPositionWeight(sObj.getDouble("position_weight"));
                info.setFinalScore(sObj.getDouble("final_score"));
                info.setIsTitle(sObj.getBoolean("is_title"));
                info.setIsFirstPara(sObj.getBoolean("is_first_para"));
                info.setIsLastPara(sObj.getBoolean("is_last_para"));
                sentences.add(info);
            }
        }
        response.setSentences(sentences);

        // 解析关键词
        JSONArray keywordsArr = root.getJSONArray("keywords");
        List<SummaryResponse.KeywordInfo> keywords = new ArrayList<>();
        if (keywordsArr != null) {
            for (int i = 0; i < keywordsArr.size(); i++) {
                JSONObject kObj = keywordsArr.getJSONObject(i);
                SummaryResponse.KeywordInfo kw = new SummaryResponse.KeywordInfo();
                kw.setWord(kObj.getString("word"));
                kw.setWeight(kObj.getDouble("weight"));
                kw.setRank(kObj.getInteger("rank"));
                keywords.add(kw);
            }
        }
        response.setKeywords(keywords);

        // 解析相似度矩阵
        JSONObject matrixObj = root.getJSONObject("similarity_matrix");
        if (matrixObj != null) {
            SummaryResponse.SimilarityMatrix matrix = new SummaryResponse.SimilarityMatrix();
            matrix.setSize(matrixObj.getIntValue("size"));
            matrix.setEdgeCount(matrixObj.getIntValue("edge_count"));

            JSONArray labelsArr = matrixObj.getJSONArray("labels");
            List<String> labels = new ArrayList<>();
            if (labelsArr != null) {
                for (int i = 0; i < labelsArr.size(); i++) labels.add(labelsArr.getString(i));
            }
            matrix.setLabels(labels);

            JSONArray dataArr = matrixObj.getJSONArray("data");
            if (dataArr != null) {
                int size = dataArr.size();
                double[][] data = new double[size][];
                for (int i = 0; i < size; i++) {
                    JSONArray row = dataArr.getJSONArray(i);
                    data[i] = new double[row.size()];
                    for (int j = 0; j < row.size(); j++) data[i][j] = row.getDoubleValue(j);
                }
                matrix.setData(data);
            }
            response.setSimilarityMatrix(matrix);
        }

        // 算法参数快照
        SummaryResponse.AlgorithmParams params = new SummaryResponse.AlgorithmParams();
        params.setSimilarityThreshold(root.getDoubleValue("similarity_threshold"));
        params.setDampingFactor(root.getDoubleValue("damping_factor"));
        params.setTitleWeight(root.getDoubleValue("title_weight"));
        params.setFirstParaWeight(root.getDoubleValue("first_para_weight"));
        params.setLastParaWeight(root.getDoubleValue("last_para_weight"));
        params.setSentenceCount(root.getIntValue("sentence_count"));
        response.setParams(params);

        return response;
    }

    /**
     * 降级处理：当Python算法不可用时，使用简单的首尾句提取
     *
     * <p>确保系统在极端情况下仍能返回基本结果
     */
    private SummaryResponse fallbackResult(String text, int sentenceCount) {
        logger.warn("[TextRank] 使用降级策略：首尾句提取");

        SummaryResponse response = new SummaryResponse();
        String[] parts = text.split("(?<=[。！？\n])");
        List<String> validParts = new ArrayList<>();
        for (String p : parts) { if (p.trim().length() > 3) validParts.add(p.trim()); }

        StringBuilder summary = new StringBuilder();
        List<SummaryResponse.SentenceInfo> sentInfos = new ArrayList<>();
        int take = Math.min(sentenceCount, validParts.size());

        // 取前N-1句 + 最后1句（模拟位置权重效果）
        for (int i = 0; i < take - 1 && i < validParts.size(); i++) {
            summary.append(validParts.get(i));
            SummaryResponse.SentenceInfo si = new SummaryResponse.SentenceInfo();
            si.setIndex(i); si.setText(validParts.get(i)); si.setScore(1.0 - i * 0.1);
            sentInfos.add(si);
        }
        if (validParts.size() > 0 && take > 0) {
            int lastIdx = validParts.size() - 1;
            summary.append(validParts.get(lastIdx));
            SummaryResponse.SentenceInfo si = new SummaryResponse.SentenceInfo();
            si.setIndex(lastIdx); si.setText(validParts.get(lastIdx)); si.setScore(0.9);
            sentInfos.add(si);
        }

        response.setSummaryText(summary.toString());
        response.setSentences(sentInfos);
        response.setKeywords(new ArrayList<>());
        // 🌟 降级策略也要回填原始文本
        response.setOriginalText(text);
        return response;
    }
}
