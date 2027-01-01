package com.freelancer.toolkit.timeentry;

import com.freelancer.toolkit.auth.entity.User;
import com.freelancer.toolkit.auth.repository.UserRepository;
import com.freelancer.toolkit.auth.service.JwtService;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import com.freelancer.toolkit.timeentry.repository.TimeEntryRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ManualTimeEntryTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ProjectRepository projectRepository;
    @Autowired
    private TimeEntryRepository timeEntryRepository;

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

    private String iso(OffsetDateTime t) {
        return t.toString();
    }

    private String extractId(String json) throws Exception {
        return mapper.readTree(json).at("/data/id").asText();
    }

    private String createManual(String token, UUID projectId, OffsetDateTime start, OffsetDateTime end)
            throws Exception {
        return mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + projectId + "\",\"start_time\":\""
                                + iso(start) + "\",\"end_time\":\"" + iso(end) + "\"}"))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void createManual_valid_returns201WithComputedDuration() throws Exception {
        User user = makeUser("manual-ok@example.com");
        String token = token(user);
        Project project = makeProject(user, "Manual Project");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(3);
        OffsetDateTime end = start.plusMinutes(90);

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\",\"start_time\":\""
                                + iso(start) + "\",\"end_time\":\"" + iso(end) + "\",\"description\":\"backfill\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.data.id").isNotEmpty())
                .andExpect(jsonPath("$.data.project_name").value("Manual Project"))
                .andExpect(jsonPath("$.data.duration_minutes").value(90))
                .andExpect(jsonPath("$.data.end_time").isNotEmpty());
    }

    @Test
    void createManual_endBeforeStart_returns400() throws Exception {
        User user = makeUser("manual-badorder@example.com");
        String token = token(user);
        Project project = makeProject(user, "P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1);
        OffsetDateTime end = start.minusMinutes(30); // end < start

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\",\"start_time\":\""
                                + iso(start) + "\",\"end_time\":\"" + iso(end) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createManual_exceeds24h_returns400() throws Exception {
        User user = makeUser("manual-toolong@example.com");
        String token = token(user);
        Project project = makeProject(user, "P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(30);
        OffsetDateTime end = start.plusHours(25); // > 24h

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\",\"start_time\":\""
                                + iso(start) + "\",\"end_time\":\"" + iso(end) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createManual_startInFuture_returns400() throws Exception {
        User user = makeUser("manual-future@example.com");
        String token = token(user);
        Project project = makeProject(user, "P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).plusHours(2); // > now+5min
        OffsetDateTime end = start.plusMinutes(30);

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\",\"start_time\":\""
                                + iso(start) + "\",\"end_time\":\"" + iso(end) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void createManual_missingEndTime_returns400() throws Exception {
        User user = makeUser("manual-noend@example.com");
        String token = token(user);
        Project project = makeProject(user, "P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(1);

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\",\"start_time\":\""
                                + iso(start) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.errors[0].field").value("endTime"));
    }

    @Test
    void createManual_crossUserProject_returns404() throws Exception {
        User userA = makeUser("manualA@example.com");
        User userB = makeUser("manualB@example.com");
        String tokenB = token(userB);
        Project projectA = makeProject(userA, "A Project");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(2);
        OffsetDateTime end = start.plusMinutes(60);

        mockMvc.perform(post("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + projectA.getId() + "\",\"start_time\":\""
                                + iso(start) + "\",\"end_time\":\"" + iso(end) + "\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void list_filterByProjectAndDateRange() throws Exception {
        User user = makeUser("manual-list@example.com");
        String token = token(user);
        Project p1 = makeProject(user, "List P1");
        Project p2 = makeProject(user, "List P2");

        LocalDate today = LocalDate.now();
        OffsetDateTime base = today.atStartOfDay().atOffset(ZoneOffset.UTC).plusHours(9);

        // p1: today, p1: yesterday, p2: today
        seed(user, p1.getId(), base.minusDays(0), 60);
        seed(user, p1.getId(), base.minusDays(1), 30);
        seed(user, p2.getId(), base.minusDays(0), 45);

        // Filter by project_id = p1 -> 2 entries
        mockMvc.perform(get("/api/v1/time-entries")
                        .param("project_id", p1.getId().toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        // Filter by start_date = today -> 2 entries (p1 today + p2 today)
        mockMvc.perform(get("/api/v1/time-entries")
                        .param("start_date", today.toString())
                        .param("end_date", today.toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        // No filter -> 3 entries
        mockMvc.perform(get("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.items[0].project_name").isNotEmpty());
    }

    private void seed(User user, UUID projectId, OffsetDateTime start, int minutes) {
        timeEntryRepository.saveAndFlush(TimeEntry.builder()
                .userId(user.getId())
                .projectId(projectId)
                .startTime(start)
                .endTime(start.plusMinutes(minutes))
                .durationMinutes(minutes)
                .build());
    }

    @Test
    void list_excludesOtherUsersEntries() throws Exception {
        User userA = makeUser("listA2@example.com");
        User userB = makeUser("listB2@example.com");
        String tokenA = token(userA);
        String tokenB = token(userB);
        Project pA = makeProject(userA, "A P");
        Project pB = makeProject(userB, "B P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(2);
        seed(userA, pA.getId(), start, 60);
        seed(userA, pA.getId(), start.minusHours(3), 30);
        seed(userB, pB.getId(), start, 45);

        mockMvc.perform(get("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(get("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void update_completedEntry_ok() throws Exception {
        User user = makeUser("manual-update@example.com");
        String token = token(user);
        Project project = makeProject(user, "Upd Project");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(3);
        String json = createManual(token, project.getId(), start, start.plusMinutes(60));
        String id = extractId(json);

        OffsetDateTime newEnd = start.plusMinutes(120);
        mockMvc.perform(put("/api/v1/time-entries/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"end_time\":\"" + iso(newEnd) + "\",\"description\":\"edited\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.duration_minutes").value(120))
                .andExpect(jsonPath("$.data.description").value("edited"));
    }

    @Test
    void update_invalidRange_returns400() throws Exception {
        User user = makeUser("manual-updbad@example.com");
        String token = token(user);
        Project project = makeProject(user, "P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(3);
        String id = extractId(createManual(token, project.getId(), start, start.plusMinutes(60)));

        // Set end before start
        OffsetDateTime badEnd = start.minusMinutes(10);
        mockMvc.perform(put("/api/v1/time-entries/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"end_time\":\"" + iso(badEnd) + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void update_crossUser_returns404() throws Exception {
        User userA = makeUser("updA@example.com");
        User userB = makeUser("updB@example.com");
        String tokenA = token(userA);
        String tokenB = token(userB);
        Project project = makeProject(userA, "A P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(3);
        String id = extractId(createManual(tokenA, project.getId(), start, start.plusMinutes(60)));

        mockMvc.perform(put("/api/v1/time-entries/" + id)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"hacked\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void delete_ownEntry_ok_thenGone() throws Exception {
        User user = makeUser("manual-del@example.com");
        String token = token(user);
        Project project = makeProject(user, "Del Project");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(3);
        String id = extractId(createManual(token, project.getId(), start, start.plusMinutes(60)));

        mockMvc.perform(delete("/api/v1/time-entries/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        // List should now be empty
        mockMvc.perform(get("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void delete_crossUser_returns404() throws Exception {
        User userA = makeUser("delA@example.com");
        User userB = makeUser("delB@example.com");
        String tokenA = token(userA);
        String tokenB = token(userB);
        Project project = makeProject(userA, "A P");

        OffsetDateTime start = OffsetDateTime.now(ZoneOffset.UTC).minusHours(3);
        String id = extractId(createManual(tokenA, project.getId(), start, start.plusMinutes(60)));

        mockMvc.perform(delete("/api/v1/time-entries/" + id)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));

        // A's entry still exists
        mockMvc.perform(get("/api/v1/time-entries")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void update_runningTimer_returns409() throws Exception {
        User user = makeUser("manual-updrun@example.com");
        String token = token(user);
        Project project = makeProject(user, "Running P");

        // Start a timer (running, end_time null)
        String startJson = mockMvc.perform(post("/api/v1/time-entries/start")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"project_id\":\"" + project.getId() + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = extractId(startJson);

        // Editing a running timer -> 409
        OffsetDateTime newEnd = OffsetDateTime.now(ZoneOffset.UTC);
        mockMvc.perform(put("/api/v1/time-entries/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"end_time\":\"" + iso(newEnd) + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
    }
}
