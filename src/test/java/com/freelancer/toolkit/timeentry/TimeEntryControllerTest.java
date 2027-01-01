package com.freelancer.toolkit.timeentry;

import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.auth.service.JwtService;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TimeEntryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    private final ObjectMapper mapper = new ObjectMapper();

    private User makeUser(String email) {
        return userRepository.saveAndFlush(User.builder()
                .email(email).passwordHash("x").name("T").isActive(true).build());
    }

    private String token(User user) {
        return jwtService.generateAccessToken(user);
    }

    private Project makeProject(User user, String name) {
        return projectRepository.saveAndFlush(Project.builder()
                .userId(user.getId()).name(name).build());
    }

    private String startTimer(String token, UUID projectId) throws Exception {
        return mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + projectId + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String extractId(String json) throws Exception {
        return mapper.readTree(json).at("/data/id").asText();
    }

    @Test
    void startTimer_returns201WithServerGeneratedStartTime() throws Exception {
        User user = makeUser("timer-start@example.com");
        String token = token(user);
        Project project = makeProject(user, "Timed Project");

        mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\",\"description\":\"working\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.project_name").value("Timed Project"))
                .andExpect(jsonPath("$.data.start_time").isNotEmpty())
                .andExpect(jsonPath("$.data.end_time").value(nullValue()))
                .andExpect(jsonPath("$.data.duration_minutes").value(nullValue()))
                .andExpect(jsonPath("$.data.description").value("working"));
    }

    @Test
    void startTimer_duplicate_returns409() throws Exception {
        User user = makeUser("timer-dup@example.com");
        String token = token(user);
        Project p1 = makeProject(user, "P1");
        Project p2 = makeProject(user, "P2");

        startTimer(token, p1.getId());

        // Second start while one is running -> 409
        mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + p2.getId() + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void startTimer_crossUserProject_returns404() throws Exception {
        User userA = makeUser("timerA@example.com");
        User userB = makeUser("timerB@example.com");
        String tokenB = token(userB);
        Project projectA = makeProject(userA, "A's Project");

        mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + projectA.getId() + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void startTimer_nonExistentProject_returns404() throws Exception {
        User user = makeUser("timer-noexist@example.com");
        String token = token(user);

        mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void startTimer_missingProjectId_returns400() throws Exception {
        User user = makeUser("timer-missing@example.com");
        String token = token(user);

        mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"no project\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("projectId"));
    }

    @Test
    void stopTimer_returns200WithDurationAtLeastOneMinute() throws Exception {
        User user = makeUser("timer-stop@example.com");
        String token = token(user);
        Project project = makeProject(user, "Stop Project");

        String startJson = startTimer(token, project.getId());
        String id = extractId(startJson);

        mockMvc.perform(post("/api/v1/time-entries/" + id + "/stop")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.end_time").isNotEmpty())
                .andExpect(jsonPath("$.data.duration_minutes", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.data.project_name").value("Stop Project"));
    }

    @Test
    void stopTimer_duplicate_returns409() throws Exception {
        User user = makeUser("timer-stopdup@example.com");
        String token = token(user);
        Project project = makeProject(user, "Dup Stop");

        String id = extractId(startTimer(token, project.getId()));

        mockMvc.perform(post("/api/v1/time-entries/" + id + "/stop")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Second stop -> 409 (idempotency guard)
        mockMvc.perform(post("/api/v1/time-entries/" + id + "/stop")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void stopTimer_nonExistent_returns404() throws Exception {
        User user = makeUser("timer-stop404@example.com");
        String token = token(user);

        mockMvc.perform(post("/api/v1/time-entries/" + UUID.randomUUID() + "/stop")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void stopTimer_crossUser_returns404() throws Exception {
        User userA = makeUser("timerStopA@example.com");
        User userB = makeUser("timerStopB@example.com");
        String tokenA = token(userA);
        String tokenB = token(userB);
        Project project = makeProject(userA, "A Timer");

        String id = extractId(startTimer(tokenA, project.getId()));

        // B tries to stop A's timer -> 404
        mockMvc.perform(post("/api/v1/time-entries/" + id + "/stop")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void running_returnsCurrentTimer() throws Exception {
        User user = makeUser("timer-running@example.com");
        String token = token(user);
        Project project = makeProject(user, "Running Project");

        startTimer(token, project.getId());

        mockMvc.perform(get("/api/v1/time-entries/running")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.project_name").value("Running Project"))
                .andExpect(jsonPath("$.data.end_time").value(nullValue()));
    }

    @Test
    void running_returnsNullDataWhenNoTimer() throws Exception {
        User user = makeUser("timer-norunning@example.com");
        String token = token(user);

        mockMvc.perform(get("/api/v1/time-entries/running")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void startAfterStop_isAllowed() throws Exception {
        User user = makeUser("timer-restart@example.com");
        String token = token(user);
        Project project = makeProject(user, "Restart Project");

        String firstId = extractId(startTimer(token, project.getId()));
        mockMvc.perform(post("/api/v1/time-entries/" + firstId + "/stop")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // After stopping, a new timer can start
        startTimer(token, project.getId());

        mockMvc.perform(get("/api/v1/time-entries/running")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.id", not(firstId)));
    }

    @Test
    void timerEndpointsRequireAuth() throws Exception {
        mockMvc.perform(post("/api/v1/time-entries/start")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/time-entries/running"))
                .andExpect(status().isUnauthorized());
    }
}
