package com.summary;

import com.fasterxml.jackson.databind.JsonNode;
import com.summary.algorithm.AlgorithmException;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 第2项：生成与历史同一路径、详情为真实数据、算法失败报错；第6项：分页 */
class SummaryFlowTest extends TestSupport {

    static final String TEXT = "新华社北京12月3日电 今天上午，国家统计局发布最新数据。数据显示，前三季度国内生产总值同比增长。"
            + "专家表示，经济运行总体平稳，结构持续优化。下一步将继续加大政策支持力度，推动高质量发展。";

    static Map<String, Object> fakeResult() {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("summary_text", "国家统计局发布最新数据。经济运行总体平稳，结构持续优化。");
        r.put("sentences", List.of(
                Map.of("index", 1, "text", "国家统计局发布最新数据。", "score", 0.31, "final_score", 0.40),
                Map.of("index", 3, "text", "经济运行总体平稳，结构持续优化。", "score", 0.22, "final_score", 0.29)));
        r.put("keywords", List.of(Map.of("word", "统计局", "weight", 0.9, "rank", 1), Map.of("word", "经济", "weight", 0.7, "rank", 2)));
        r.put("similarity_matrix", Map.of("size", 2, "labels", List.of("S1", "S2"),
                "data", List.of(List.of(0, 1, 0.37)), "edge_count", 1));
        r.put("total_sentences", 5);
        r.put("iterations", 12);
        return r;
    }

    Map<String, Object> req(String title) {
        Map<String, Object> m = new HashMap<>();
        m.put("text", TEXT);
        m.put("title", title);
        m.put("sentenceCount", 2);
        m.put("category", "财经");
        return m;
    }

    @Test
    void generateStoresOneRecordAndDetailReplaysRealVisualization() throws Exception {
        when(textrankProcessor.process(any())).thenReturn(fakeResult());
        String token = login("alice");

        JsonNode gen = postJson("/summary/generate", req("统计局发布数据"), token);
        assertThat(gen.path("code").asInt()).isEqualTo(200);
        long id = gen.path("data").path("recordId").asLong();
        assertThat(gen.path("data").path("title").asText()).isEqualTo("统计局发布数据");

        // 历史列表能看到同一条
        JsonNode page = body(mvc.perform(get("/history/page").header("Authorization", token)).andReturn());
        assertThat(page.path("data").path("total").asInt()).isEqualTo(1);
        assertThat(page.path("data").path("records").get(0).path("id").asLong()).isEqualTo(id);
        assertThat(page.path("data").path("records").get(0).has("resultJson")).isFalse();

        // 详情返回生成时保存的得分与矩阵
        JsonNode d = body(mvc.perform(get("/summary/" + id).header("Authorization", token)).andReturn()).path("data");
        assertThat(d.path("hasVisualization").asBoolean()).isTrue();
        assertThat(d.path("sentences").get(0).path("final_score").asDouble()).isEqualTo(0.40);
        assertThat(d.path("similarityMatrix").path("data").get(0).get(2).asDouble()).isEqualTo(0.37);
        assertThat(d.path("keywords").get(0).path("word").asText()).isEqualTo("统计局");

        // 评分写在同一条记录上
        mvc.perform(put("/history/score").param("id", String.valueOf(id)).param("score", "4").header("Authorization", token));
        Integer score = jdbc.queryForObject("SELECT score FROM t_summary_record WHERE id=?", Integer.class, id);
        assertThat(score).isEqualTo(4);
    }

    @Test
    void emptyTitleFallsBackToFirstSentence() throws Exception {
        when(textrankProcessor.process(any())).thenReturn(fakeResult());
        JsonNode gen = postJson("/summary/generate", req(""), login("alice"));
        assertThat(gen.path("data").path("title").asText()).startsWith("新华社北京12月3日电");
    }

    @Test
    void algorithmFailureIsReportedAndNothingIsSaved() throws Exception {
        when(textrankProcessor.process(any())).thenThrow(new AlgorithmException("Python 脚本执行失败（退出码 1）"));
        JsonNode r = postJson("/summary/generate", req("t"), login("alice"));
        assertThat(r.path("code").asInt()).isEqualTo(502);
        assertThat(r.path("message").asText()).contains("摘要算法执行失败");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM t_summary_record", Integer.class)).isZero();
    }

    @Test
    void textLengthIsValidated() throws Exception {
        Map<String, Object> m = req("t");
        m.put("text", "太短");
        JsonNode r = postJson("/summary/generate", m, login("alice"));
        assertThat(r.path("code").asInt()).isEqualTo(400);
    }

    @Test
    void usersCannotSeeOrTouchOthersRecords() throws Exception {
        when(textrankProcessor.process(any())).thenReturn(fakeResult());
        long id = postJson("/summary/generate", req("alice 的"), login("alice")).path("data").path("recordId").asLong();
        String bob = login("bob");

        for (String url : new String[]{"/summary/" + id, "/history/" + id, "/summary/" + id + "/export/txt", "/summary/" + id + "/export/json"}) {
            JsonNode r = body(mvc.perform(get(url).header("Authorization", bob)).andReturn());
            assertThat(r.path("code").asInt()).as(url).isEqualTo(404);
        }
        JsonNode del = body(mvc.perform(delete("/history/" + id).header("Authorization", bob)).andReturn());
        assertThat(del.path("code").asInt()).isEqualTo(404);
        JsonNode rate = body(mvc.perform(put("/history/score").param("id", "" + id).param("score", "1").header("Authorization", bob)).andReturn());
        assertThat(rate.path("code").asInt()).isEqualTo(404);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM t_summary_record WHERE id=? AND score IS NULL", Integer.class, id)).isEqualTo(1);
    }

    @Test
    void paginationLimitsRowsAndReportsTotal() throws Exception {
        for (int i = 0; i < 15; i++) {
            jdbc.update("INSERT INTO t_summary_record (user_id, title, original_text, summary_text, category) VALUES (?,?,?,?,?)",
                    aliceId, "第" + i + "条", "原文" + i, "摘要" + i, i % 2 == 0 ? "财经" : "体育");
        }
        jdbc.update("INSERT INTO t_summary_record (user_id, title, original_text, summary_text) VALUES (?,?,?,?)", bobId, "bob", "x", "y");
        String token = login("alice");

        JsonNode p1 = body(mvc.perform(get("/history/page").param("pageNum", "1").param("pageSize", "10").header("Authorization", token)).andReturn()).path("data");
        assertThat(p1.path("records").size()).isEqualTo(10);
        assertThat(p1.path("total").asInt()).isEqualTo(15);

        JsonNode p2 = body(mvc.perform(get("/history/page").param("pageNum", "2").param("pageSize", "10").header("Authorization", token)).andReturn()).path("data");
        assertThat(p2.path("records").size()).isEqualTo(5);

        JsonNode cat = body(mvc.perform(get("/history/page").param("category", "财经").header("Authorization", token)).andReturn()).path("data");
        assertThat(cat.path("total").asInt()).isEqualTo(8);
    }

    @Test
    void legacyRecordWithoutResultJsonSaysNoVisualization() throws Exception {
        jdbc.update("INSERT INTO t_summary_record (user_id, title, original_text, summary_text) VALUES (?,?,?,?)", aliceId, "旧", "原文", "摘要");
        Long id = jdbc.queryForObject("SELECT id FROM t_summary_record WHERE title='旧'", Long.class);
        JsonNode d = body(mvc.perform(get("/summary/" + id).header("Authorization", login("alice"))).andReturn()).path("data");
        assertThat(d.path("hasVisualization").asBoolean()).isFalse();
        assertThat(d.path("similarityMatrix").isMissingNode() || d.path("similarityMatrix").isNull()).isTrue();
    }
}
