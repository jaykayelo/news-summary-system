package com.summary;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.summary.algorithm.TextrankProcessor;
import com.summary.entity.User;
import com.summary.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 集成测试基类：每个用例前清空数据，预置 alice / bob（普通用户）与 admin（管理员）
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class TestSupport {

    protected static final String PWD = "secret123";

    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper json;
    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected UserMapper userMapper;
    @Autowired protected PasswordEncoder encoder;

    /** 不真正启动 Python，由用例决定返回或抛错 */
    @MockBean protected TextrankProcessor textrankProcessor;

    protected Long aliceId, bobId, adminId;

    @BeforeEach
    void resetData() {
        for (String t : new String[]{"t_summary_record", "t_admin_apply", "t_announcement", "t_user", "t_operation_log", "t_banned_word"}) {
            jdbc.execute("DELETE FROM " + t);
        }
        aliceId = createUser("alice", 0);
        bobId = createUser("bob", 0);
        adminId = createUser("admin", 1);
    }

    protected Long createUser(String name, int role) {
        User u = new User();
        u.setUsername(name);
        u.setPassword(encoder.encode(PWD));
        u.setRealName(name);
        u.setRole(role);
        u.setStatus(0);
        userMapper.insert(u);
        return u.getId();
    }

    /** 通过登录接口拿 "Bearer xxx" */
    protected String login(String username) throws Exception {
        JsonNode r = postJson("/auth/login", Map.of("username", username, "password", PWD), null);
        if (r.path("code").asInt() != 200) throw new IllegalStateException("login failed: " + r);
        return r.path("data").path("token").asText();
    }

    protected JsonNode postJson(String url, Object body, String token) throws Exception {
        var req = post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (token != null) req.header("Authorization", token);
        return body(mvc.perform(req).andReturn());
    }

    protected JsonNode body(MvcResult r) throws Exception {
        String s = r.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        return s.isEmpty() ? json.createObjectNode() : json.readTree(s);
    }
}
