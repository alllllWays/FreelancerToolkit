package com.freelancer.toolkit.project;

import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.auth.service.JwtService;
import com.freelancer.toolkit.client.entity.Client;
import com.freelancer.toolkit.client.repository.ClientRepository;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.entity.ProjectStatus;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import com.freelancer.toolkit.timeentry.repository.TimeEntryRepository;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ProjectControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ClientRepository clientRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private TimeEntryRepository timeEntryRepository;

    private final ObjectMapper mapper = new ObjectMapper();

    private User makeUser(String email) {
        return userRepository.save(User.builder()
                .email(email).passwordHash("x").name("T").isActive(true).build());
    }

    private String token(User user) {
        return jwtService.generateAccessToken(user);
    }

    private String createProject(String token, String body) throws Exception {
        return mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String extractId(String json) throws Exception {
        return mapper.readTree(json).at("/data/id").asText();
    }

    @Test
    void createProject_returns201() throws Exception {
        User user = makeUser("proj-create@example.com");
        String token = token(user);

        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"New Project\",\"description\":\"desc\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.name").value("New Project"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.total_minutes").value(0));
    }

    @Test
    void createProject_blankName_returns400() throws Exception {
        User user = makeUser("proj-blank@example.com");
        String token = token(user);

        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createProject_withOwnClient_ok() throws Exception {
        User user = makeUser("proj-client@example.com");
        String token = token(user);
        Client client = clientRepository.saveAndFlush(Client.builder()
                .userId(user.getId()).name("My Client").build());

        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"P\",\"client_id\":\"" + client.getId() + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.client_name").value("My Client"));
    }

    @Test
    void createProject_withOtherUsersClient_returns400() throws Exception {
        User userA = makeUser("projA@example.com");
        User userB = makeUser("projB@example.com");
        String tokenB = token(userB);

        // A's client
        Client clientA = clientRepository.saveAndFlush(Client.builder()
                .userId(userA.getId()).name("A Client").build());

        // B tries to use A's client -> 400
        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"P\",\"client_id\":\"" + clientA.getId() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createProject_withNonExistentClient_returns400() throws Exception {
        User user = makeUser("proj-noexist@example.com");
        String token = token(user);

        mockMvc.perform(post("/api/v1/projects")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"P\",\"client_id\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void statusTransition_activeToPaused_ok() throws Exception {
        User user = makeUser("proj-st1@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"P\"}"));

        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAUSED"));
    }

    @Test
    void statusTransition_pausedBackToActive_ok() throws Exception {
        User user = makeUser("proj-st2@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"P\"}"));

        // ACTIVE -> PAUSED
        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAUSED\"}"))
                .andExpect(status().isOk());

        // PAUSED -> ACTIVE
        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    @Test
    void statusTransition_activeToCompleted_ok() throws Exception {
        User user = makeUser("proj-st3@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"P\"}"));

        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void statusTransition_terminalToAny_returns409() throws Exception {
        User user = makeUser("proj-st4@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"P\"}"));

        // ACTIVE -> COMPLETED (terminal)
        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isOk());

        // COMPLETED -> ACTIVE (illegal) -> 409
        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void statusTransition_sameState_returns409() throws Exception {
        User user = makeUser("proj-st5@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"P\"}"));

        // ACTIVE -> ACTIVE (not in allowed set) -> 409
        mockMvc.perform(put("/api/v1/projects/" + id + "/status")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void detail_totalMinutesAggregatesCompletedEntries() throws Exception {
        User user = makeUser("proj-sum@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"P\"}"));
        UUID projectId = UUID.fromString(id);

        // Seed: 2 completed entries (30 + 45 = 75) and 1 in-progress (should be ignored)
        timeEntryRepository.saveAndFlush(TimeEntry.builder()
                .userId(user.getId()).projectId(projectId)
                .startTime(OffsetDateTime.now().minusHours(2))
                .endTime(OffsetDateTime.now().minusHours(1))
                .durationMinutes(30).build());
        timeEntryRepository.saveAndFlush(TimeEntry.builder()
                .userId(user.getId()).projectId(projectId)
                .startTime(OffsetDateTime.now().minusHours(5))
                .endTime(OffsetDateTime.now().minusHours(4))
                .durationMinutes(45).build());
        timeEntryRepository.saveAndFlush(TimeEntry.builder()
                .userId(user.getId()).projectId(projectId)
                .startTime(OffsetDateTime.now().minusMinutes(10))
                .endTime(null).durationMinutes(null).build());

        mockMvc.perform(get("/api/v1/projects/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total_minutes").value(75));
    }

    @Test
    void archive_thenDetailReturns404_andListExcludes() throws Exception {
        User user = makeUser("proj-arch@example.com");
        String token = token(user);
        String id = extractId(createProject(token, "{\"name\":\"Archive Me\"}"));

        mockMvc.perform(delete("/api/v1/projects/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // Detail after archive -> 404
        mockMvc.perform(get("/api/v1/projects/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        // List excludes archived
        mockMvc.perform(get("/api/v1/projects")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void crossUserProjectAccess_returns404() throws Exception {
        User userA = makeUser("projXA@example.com");
        User userB = makeUser("projXB@example.com");
        String tokenA = token(userA);
        String tokenB = token(userB);
        String id = extractId(createProject(tokenA, "{\"name\":\"A's Project\"}"));

        mockMvc.perform(get("/api/v1/projects/" + id)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void list_filterByStatusAndClientId() throws Exception {
        User user = makeUser("proj-filter@example.com");
        String token = token(user);
        Client client = clientRepository.saveAndFlush(Client.builder()
                .userId(user.getId()).name("Filter Client").build());

        createProject(token, "{\"name\":\"P1\",\"status\":\"ACTIVE\"}");
        createProject(token, "{\"name\":\"P2\",\"status\":\"PAUSED\"}");
        createProject(token, "{\"name\":\"P3\",\"client_id\":\"" + client.getId() + "\"}");

        // Filter by status=PAUSED
        mockMvc.perform(get("/api/v1/projects")
                        .param("status", "PAUSED")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("P2"));

        // Filter by client_id
        mockMvc.perform(get("/api/v1/projects")
                        .param("client_id", client.getId().toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].name").value("P3"));
    }

    @Test
    void listWithoutToken_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/projects"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(401));
    }
}
