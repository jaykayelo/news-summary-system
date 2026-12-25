package com.summary;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

/** 第4项：管理员申请全流程；第5项：个人中心与公告 */
class AdminApplyProfileTest extends TestSupport {

    Map<String, Object> application(String name) {
        return Map.of("username", name, "password", "applyPwd1", "email", name + "@example.com",
                "realName", "申请人", "reason", "负责内容审核与用户管理");
    }

    @Test
    void applyReviewApproveThenLoginAsAdmin() throws Exception {
        JsonNode a = postJson("/admin-apply/apply", application("carol"), null);
        assertThat(a.path("code").asInt()).isEqualTo(200);
        long applyId = a.path("data").asLong();

        JsonNode pending = postJson("/auth/login", Map.of("username", "carol", "password", "applyPwd1"), null);
        assertThat(pending.path("message").asText()).contains("审核中");

        // 普通用户不能审核
        mvc.perform(put("/admin-apply/review/" + applyId).param("status", "1").header("Authorization", login("alice")))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isForbidden());

        // 列表不泄露密码
        String admin = login("admin");
        String list = mvc.perform(get("/admin-apply/page").header("Authorization", admin)).andReturn()
                .getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(list).contains("carol").doesNotContain("password");

        JsonNode rv = body(mvc.perform(put("/admin-apply/review/" + applyId).param("status", "1").header("Authorization", admin)).andReturn());
        assertThat(rv.path("code").asInt()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT reviewer_id FROM t_admin_apply WHERE id=?", Long.class, applyId)).isEqualTo(adminId);

        JsonNode ok = postJson("/auth/login", Map.of("username", "carol", "password", "applyPwd1"), null);
        assertThat(ok.path("data").path("role").asText()).isEqualTo("admin");

        // 不能重复审核
        JsonNode again = body(mvc.perform(put("/admin-apply/review/" + applyId).param("status", "2").header("Authorization", admin)).andReturn());
        assertThat(again.path("code").asInt()).isNotEqualTo(200);
    }

    @Test
    void rejectedApplicantSeesReasonAndCanReapply() throws Exception {
        long id = postJson("/admin-apply/apply", application("dave"), null).path("data").asLong();
        String admin = login("admin");
        mvc.perform(put("/admin-apply/review/" + id).param("status", "2").param("reviewNote", "资料不全").header("Authorization", admin));

        JsonNode msg = postJson("/auth/login", Map.of("username", "dave", "password", "applyPwd1"), null);
        assertThat(msg.path("message").asText()).contains("未通过").contains("资料不全");

        JsonNode re = postJson("/admin-apply/apply", application("dave"), null);
        assertThat(re.path("code").asInt()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM t_admin_apply WHERE username='dave'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT review_note FROM t_admin_apply WHERE username='dave'", String.class)).isNull();
    }

    @Test
    void applyRequiresReasonAndFreeUsername() throws Exception {
        JsonNode noReason = postJson("/admin-apply/apply", Map.of("username", "erin", "password", "applyPwd1", "email", "e@example.com"), null);
        assertThat(noReason.path("code").asInt()).isEqualTo(400);
        JsonNode taken = postJson("/admin-apply/apply", application("alice"), null);
        assertThat(taken.path("message").asText()).contains("已被注册");
    }

    @Test
    void profileReadsAndUpdatesOwnData() throws Exception {
        String token = login("alice");
        JsonNode p = body(mvc.perform(get("/user/profile").header("Authorization", token)).andReturn()).path("data");
        assertThat(p.path("username").asText()).isEqualTo("alice");
        assertThat(p.has("password")).isFalse();

        JsonNode bad = body(mvc.perform(put("/user/profile").header("Authorization", token).contentType("application/json")
                .content("{\"phone\":\"12345\"}")).andReturn());
        assertThat(bad.path("code").asInt()).isEqualTo(400);

        JsonNode ok = body(mvc.perform(put("/user/profile").header("Authorization", token).contentType("application/json")
                .content("{\"nickname\":\"小艾\",\"phone\":\"13800138000\"}")).andReturn());
        assertThat(ok.path("data").path("nickname").asText()).isEqualTo("小艾");
        assertThat(jdbc.queryForObject("SELECT phone FROM t_user WHERE id=?", String.class, aliceId)).isEqualTo("13800138000");
        // 不能借资料接口改角色
        mvc.perform(put("/user/profile").header("Authorization", token).contentType("application/json").content("{\"role\":\"1\"}"));
        assertThat(jdbc.queryForObject("SELECT role FROM t_user WHERE id=?", Integer.class, aliceId)).isZero();
    }

    @Test
    void publicAnnouncementsOnlyShowPublishedAndPublisherComesFromToken() throws Exception {
        String admin = login("admin");
        postJson("/admin/announcements", Map.of("title", "已发布", "content", "内容", "status", 1, "publisherName", "伪造"), admin);
        postJson("/admin/announcements", Map.of("title", "草稿", "content", "内容", "status", 0), admin);

        JsonNode list = body(mvc.perform(get("/announcement/list")).andReturn()).path("data");
        assertThat(list.size()).isEqualTo(1);
        assertThat(list.get(0).path("title").asText()).isEqualTo("已发布");
        assertThat(list.get(0).path("publisherName").asText()).isEqualTo("admin");

        // 普通用户不能发公告
        JsonNode r = postJson("/admin/announcements", Map.of("title", "x", "content", "y"), login("alice"));
        assertThat(r.path("code").asInt()).isEqualTo(403);
    }
}
