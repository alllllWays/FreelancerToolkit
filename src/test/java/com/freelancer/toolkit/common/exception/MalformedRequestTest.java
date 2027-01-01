package com.freelancer.toolkit.common.exception;

import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.auth.service.JwtService;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 非法输入回归测试：PRD 要求客户端错误返回 400（未映射路径返回 404），
 * 而不是落入兜底 500「服务暂时不可用」。
 *
 * <p>覆盖三类根因：
 * <ul>
 *   <li>请求体不可读 —— JSON 语法错误、枚举/数字/时间字段类型不匹配、缺少请求体</li>
 *   <li>路径变量与查询参数类型不匹配 —— 非法 UUID、非数字分页、非法日期</li>
 *   <li>未映射路径 —— 404，与「越权/不存在统一 404」语义一致</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MalformedRequestTest {

    private static final String NOT_A_UUID = "not-a-uuid";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    private String tokenFor(String email) {
        User user = userRepository.saveAndFlush(User.builder()
                .email(email)
                .passwordHash("irrelevant")
                .name("Tester")
                .isActive(true)
                .build());
        return jwtService.generateAccessToken(user);
    }

    private String createProject(String token, String name) throws Exception {
        String json = mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        ObjectMapper mapper = new ObjectMapper();
        return mapper.readTree(json).at("/data/id").asText();
    }

    // ---------- 请求体不可读 ----------

    @Test
    void statusUpdate_illegalEnumValue_returns400() throws Exception {
        String token = tokenFor("malformed-enum@example.com");
        String projectId = createProject(token, "Enum Project");

        mockMvc.perform(put("/api/v1/projects/" + projectId + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"WHATEVER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createProject_illegalEnumValue_returns400() throws Exception {
        String token = tokenFor("malformed-enum2@example.com");

        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad Status\",\"status\":\"WHATEVER\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createProject_nonNumericBudget_returns400() throws Exception {
        String token = tokenFor("malformed-budget@example.com");

        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bad Budget\",\"budget\":\"abc\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void manualTimeEntry_illegalTimestamp_returns400() throws Exception {
        String token = tokenFor("malformed-time@example.com");
        String projectId = createProject(token, "Time Project");

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + projectId + "\",\"start_time\":\"bogus\",\"end_time\":\"bogus\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createClient_emptyBody_returns400() throws Exception {
        String token = tokenFor("malformed-empty@example.com");

        mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createClient_brokenJson_returns400() throws Exception {
        String token = tokenFor("malformed-json@example.com");

        mockMvc.perform(post("/api/v1/clients")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    // ---------- 路径变量 / 查询参数类型不匹配 ----------

    @Test
    void getClient_illegalUuid_returns400() throws Exception {
        String token = tokenFor("malformed-uuid1@example.com");

        mockMvc.perform(get("/api/v1/clients/" + NOT_A_UUID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void getProject_illegalUuid_returns400() throws Exception {
        String token = tokenFor("malformed-uuid2@example.com");

        mockMvc.perform(get("/api/v1/projects/" + NOT_A_UUID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    /** time-entries 无 GET /{id} 路由，用 DELETE /{id} 触发路径变量类型转换失败。 */
    @Test
    void deleteTimeEntry_illegalUuid_returns400() throws Exception {
        String token = tokenFor("malformed-uuid3@example.com");

        mockMvc.perform(delete("/api/v1/time-entries/" + NOT_A_UUID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void listProjects_illegalClientUuid_returns400() throws Exception {
        String token = tokenFor("malformed-uuid4@example.com");

        mockMvc.perform(get("/api/v1/projects")
                        .param("client_id", NOT_A_UUID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void listTimeEntries_illegalProjectUuid_returns400() throws Exception {
        String token = tokenFor("malformed-uuid5@example.com");

        mockMvc.perform(get("/api/v1/time-entries")
                        .param("project_id", NOT_A_UUID)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void listProjects_nonNumericPage_returns400() throws Exception {
        String token = tokenFor("malformed-page@example.com");

        mockMvc.perform(get("/api/v1/projects")
                        .param("page", "abc")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    /** end_date 必填，传合法值以隔离 start_date 的类型转换失败。 */
    @Test
    void projectDistribution_illegalDate_returns400() throws Exception {
        String token = tokenFor("malformed-date@example.com");

        mockMvc.perform(get("/api/v1/reports/project-distribution")
                        .param("start_date", "bogus")
                        .param("end_date", "2027-01-31")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    // ---------- 未映射路径 ----------

    @Test
    void unknownApiPath_returns404() throws Exception {
        String token = tokenFor("malformed-404@example.com");

        mockMvc.perform(get("/api/v1/does-not-exist")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }
}
