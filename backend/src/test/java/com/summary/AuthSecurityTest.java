package com.summary;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 第1项：登录校验与角色权限 */
class AuthSecurityTest extends TestSupport {

    @Test
    void protectedApiWithoutTokenIs401() throws Exception {
        mvc.perform(get("/history/page")).andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/info")).andExpect(status().isUnauthorized());
    }

    @Test
    void forgedUserIdHeaderIsIgnored() throws Exception {
        mvc.perform(get("/history/page").header("X-User-Id", String.valueOf(adminId)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenIs401() throws Exception {
        String token = login("alice");
        mvc.perform(get("/auth/info").header("Authorization", token + "x"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/auth/info").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void normalUserCannotUseAdminApis() throws Exception {
        String token = login("alice");
        for (String url : new String[]{"/admin/users", "/admin/records", "/admin-apply/page", "/operation-log/page", "/banned-word/page", "/banned-word/count", "/admin/stopwords"}) {
            int st = mvc.perform(get(url).header("Authorization", token)).andReturn().getResponse().getStatus();
            assertThat(st).as(url).isEqualTo(403);
        }
    }

    @Test
    void normalUserCanStillCheckBannedWords() throws Exception {
        JsonNode r = postJson("/banned-word/check", Map.of("text", "正常内容"), login("alice"));
        assertThat(r.path("code").asInt()).isEqualTo(200);
    }

    @Test
    void adminCanUseAdminApisAndPasswordsAreNeverReturned() throws Exception {
        String token = login("admin");
        var r = mvc.perform(get("/admin/users").header("Authorization", token))
                .andExpect(status().isOk()).andReturn();
        String raw = r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(raw).contains("alice").doesNotContain("password").doesNotContain("$2a$");
    }

    @Test
    void disabledUserTokenStopsWorkingImmediately() throws Exception {
        String token = login("alice");
        mvc.perform(get("/auth/info").header("Authorization", token)).andExpect(status().isOk());
        jdbc.update("UPDATE t_user SET status = 1 WHERE id = ?", aliceId);
        mvc.perform(get("/auth/info").header("Authorization", token)).andExpect(status().isUnauthorized());
    }

    @Test
    void demotedAdminLosesAccessWithOldToken() throws Exception {
        String token = login("admin");
        jdbc.update("UPDATE t_user SET role = 0 WHERE id = ?", adminId);
        mvc.perform(get("/admin/users").header("Authorization", token)).andExpect(status().isForbidden());
    }

    @Test
    void registerIgnoresRoleFieldAndValidatesInput() throws Exception {
        JsonNode r = postJson("/auth/register",
                Map.of("username", "mallory", "password", "secret123", "email", "m@example.com", "role", 1), null);
        assertThat(r.path("code").asInt()).isEqualTo(200);
        Integer role = jdbc.queryForObject("SELECT role FROM t_user WHERE username='mallory'", Integer.class);
        assertThat(role).isZero();

        JsonNode bad = postJson("/auth/register", Map.of("username", "x", "password", "1"), null);
        assertThat(bad.path("code").asInt()).isEqualTo(400);
    }

    @Test
    void wrongPasswordAndUnknownUserGiveSameMessage() throws Exception {
        JsonNode a = postJson("/auth/login", Map.of("username", "alice", "password", "nope"), null);
        JsonNode b = postJson("/auth/login", Map.of("username", "nobody", "password", "nope"), null);
        assertThat(a.path("message").asText()).isEqualTo(b.path("message").asText()).isEqualTo("用户名或密码错误");
    }

    @Test
    void changePasswordValidatesOldAndNew() throws Exception {
        String token = login("alice");
        var put = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/auth/password")
                .header("Authorization", token).contentType("application/json");
        JsonNode weak = body(mvc.perform(put.content("{\"oldPassword\":\"secret123\",\"newPassword\":\"123\"}")).andReturn());
        assertThat(weak.path("code").asInt()).isEqualTo(400);
        JsonNode wrongOld = body(mvc.perform(put.content("{\"oldPassword\":\"bad\",\"newPassword\":\"newsecret1\"}")).andReturn());
        assertThat(wrongOld.path("code").asInt()).isEqualTo(400);
        JsonNode ok = body(mvc.perform(put.content("{\"oldPassword\":\"secret123\",\"newPassword\":\"newsecret1\"}")).andReturn());
        assertThat(ok.path("code").asInt()).isEqualTo(200);
        JsonNode relogin = postJson("/auth/login", Map.of("username", "alice", "password", "newsecret1"), null);
        assertThat(relogin.path("code").asInt()).isEqualTo(200);
    }
}
