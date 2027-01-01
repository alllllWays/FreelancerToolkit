package com.freelancer.toolkit.report;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReportControllerTest {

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
    private static final ZoneId ZONE = ZoneId.systemDefault();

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

    private void makeEntry(UUID userId, UUID projectId, LocalDate day, int minutes) {
        OffsetDateTime start = day.atTime(9, 0).atZone(ZONE).toOffsetDateTime();
        timeEntryRepository.saveAndFlush(TimeEntry.builder()
                .userId(userId)
                .projectId(projectId)
                .startTime(start)
                .endTime(start.plusMinutes(minutes))
                .durationMinutes(minutes)
                .build());
    }

    private JsonNode data(String body) throws Exception {
        return mapper.readTree(body).at("/data");
    }

    private String fetchJson(String token, String path) throws Exception {
        return mockMvc.perform(get(path)
                        .header("Authorization", "Bearer " + token))
                .andReturn().getResponse().getContentAsString();
    }

    // ---------- work-hours ----------

    @Test
    void workHours_emptyData_returnsZerosAndEmptyArray_not404or500() throws Exception {
        User user = makeUser("report-empty@example.com");
        mockMvc.perform(get("/api/v1/reports/work-hours?period=month")
                        .header("Authorization", "Bearer " + token(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total_minutes").value(0))
                .andExpect(jsonPath("$.data.total_hours").value(0))
                .andExpect(jsonPath("$.data.daily_stats", empty()));
    }

    @Test
    void workHours_monthPeriod_aggregatesOnlyWithinCurrentMonth() throws Exception {
        User user = makeUser("report-month@example.com");
        Project project = makeProject(user, "P1");
        LocalDate today = LocalDate.now(ZONE);
        LocalDate firstDay = today.withDayOfMonth(1);
        LocalDate lastDay = today.with(TemporalAdjusters.lastDayOfMonth());

        makeEntry(user.getId(), project.getId(), firstDay, 60);
        makeEntry(user.getId(), project.getId(), firstDay, 30); // same day, aggregates
        makeEntry(user.getId(), project.getId(), lastDay, 90);
        // outside current month: must be excluded
        makeEntry(user.getId(), project.getId(), firstDay.minusDays(1), 500);
        makeEntry(user.getId(), project.getId(), lastDay.plusDays(1), 500);

        String body = fetchJson(token(user), "/api/v1/reports/work-hours?period=month");
        JsonNode d = data(body);

        assertEquals(180, d.get("total_minutes").asLong());
        assertEquals(3.0, d.get("total_hours").asDouble(), 0.001);
        assertEquals(2, d.get("daily_stats").size()); // only two distinct days
        // daily_stats sorted ascending by date
        assertEquals(firstDay.toString(), d.get("daily_stats").get(0).get("date").asText());
        assertEquals(90, d.get("daily_stats").get(0).get("minutes").asLong());
        assertEquals(1.5, d.get("daily_stats").get(0).get("hours").asDouble(), 0.001);
        assertEquals(lastDay.toString(), d.get("daily_stats").get(1).get("date").asText());
    }

    @Test
    void workHours_weekPeriod_usesNaturalWeekMondayStart() throws Exception {
        User user = makeUser("report-week@example.com");
        Project project = makeProject(user, "P1");
        LocalDate today = LocalDate.now(ZONE);
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        LocalDate previousMonday = monday.minusWeeks(1);

        makeEntry(user.getId(), project.getId(), monday, 120);
        makeEntry(user.getId(), project.getId(), sunday, 60);
        makeEntry(user.getId(), project.getId(), previousMonday, 999); // excluded

        String body = fetchJson(token(user), "/api/v1/reports/work-hours?period=week");
        JsonNode d = data(body);

        assertEquals(180, d.get("total_minutes").asLong());
        assertEquals(2, d.get("daily_stats").size());
        assertEquals(monday.toString(), d.get("daily_stats").get(0).get("date").asText());
        assertEquals(sunday.toString(), d.get("daily_stats").get(1).get("date").asText());
    }

    @Test
    void workHours_excludesRunningTimer() throws Exception {
        User user = makeUser("report-running@example.com");
        Project project = makeProject(user, "P1");
        LocalDate today = LocalDate.now(ZONE);
        makeEntry(user.getId(), project.getId(), today, 60);
        // running timer (end_time null) must be excluded
        timeEntryRepository.saveAndFlush(TimeEntry.builder()
                .userId(user.getId()).projectId(project.getId())
                .startTime(today.atTime(10, 0).atZone(ZONE).toOffsetDateTime())
                .endTime(null).durationMinutes(null).build());

        String body = fetchJson(token(user), "/api/v1/reports/work-hours?period=month");
        JsonNode d = data(body);

        assertEquals(60, d.get("total_minutes").asLong());
        assertEquals(1, d.get("daily_stats").size());
    }

    @Test
    void workHours_invalidPeriod_returns400() throws Exception {
        User user = makeUser("report-badperiod@example.com");
        mockMvc.perform(get("/api/v1/reports/work-hours?period=year")
                        .header("Authorization", "Bearer " + token(user)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void workHours_requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/reports/work-hours?period=week"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void workHours_isolatesOtherUsersData() throws Exception {
        User userA = makeUser("report-isoA@example.com");
        User userB = makeUser("report-isoB@example.com");
        Project projectA = makeProject(userA, "A");
        Project projectB = makeProject(userB, "B");
        LocalDate today = LocalDate.now(ZONE);
        makeEntry(userA.getId(), projectA.getId(), today, 60);
        makeEntry(userB.getId(), projectB.getId(), today, 300);

        String body = fetchJson(token(userA), "/api/v1/reports/work-hours?period=month");
        JsonNode d = data(body);

        assertEquals(60, d.get("total_minutes").asLong());
    }

    // ---------- project-distribution ----------

    @Test
    void projectDistribution_emptyData_returnsZerosAndEmptyArray_not404or500() throws Exception {
        User user = makeUser("report-dist-empty@example.com");
        LocalDate today = LocalDate.now(ZONE);
        mockMvc.perform(get("/api/v1/reports/project-distribution")
                        .param("start_date", today.minusDays(7).toString())
                        .param("end_date", today.toString())
                        .header("Authorization", "Bearer " + token(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total_minutes").value(0))
                .andExpect(jsonPath("$.data.distribution", empty()));
    }

    @Test
    void projectDistribution_sumsTo100_withThirdSplit() throws Exception {
        User user = makeUser("report-dist-third@example.com");
        Project p1 = makeProject(user, "Alpha");
        Project p2 = makeProject(user, "Beta");
        Project p3 = makeProject(user, "Gamma");
        LocalDate start = LocalDate.now(ZONE).minusDays(10);
        LocalDate end = LocalDate.now(ZONE);
        // 1/3 each: naive per-item rounding would give 33.3*3 = 99.9
        makeEntry(user.getId(), p1.getId(), end, 100);
        makeEntry(user.getId(), p2.getId(), end, 100);
        makeEntry(user.getId(), p3.getId(), end, 100);

        String body = fetchJson(token(user),
                "/api/v1/reports/project-distribution?start_date=" + start + "&end_date=" + end);
        JsonNode d = data(body);

        assertEquals(300, d.get("total_minutes").asLong());
        JsonNode dist = d.get("distribution");
        assertEquals(3, dist.size());

        double sum = 0;
        for (JsonNode item : dist) {
            sum += item.get("percentage").asDouble();
        }
        assertEquals(100.0, sum, 0.1); // PRD: sum must be 100 ± 0.1
    }

    @Test
    void projectDistribution_includesProjectNameAndOrdersByMinutesDesc() throws Exception {
        User user = makeUser("report-dist-order@example.com");
        Project p1 = makeProject(user, "Small");
        Project p2 = makeProject(user, "Big");
        LocalDate start = LocalDate.now(ZONE).minusDays(5);
        LocalDate end = LocalDate.now(ZONE);
        makeEntry(user.getId(), p1.getId(), end, 30);
        makeEntry(user.getId(), p2.getId(), end, 90);

        String body = fetchJson(token(user),
                "/api/v1/reports/project-distribution?start_date=" + start + "&end_date=" + end);
        JsonNode dist = data(body).get("distribution");

        assertEquals(2, dist.size());
        assertEquals("Big", dist.get(0).get("project_name").asText());
        assertEquals(90, dist.get(0).get("minutes").asLong());
        assertEquals(75.0, dist.get(0).get("percentage").asDouble(), 0.001);
        assertEquals("Small", dist.get(1).get("project_name").asText());
        assertEquals(25.0, dist.get(1).get("percentage").asDouble(), 0.001);
        assertEquals(p2.getId().toString(), dist.get(0).get("project_id").asText());
    }

    @Test
    void projectDistribution_onlyCountsEntriesWithinDateRange() throws Exception {
        User user = makeUser("report-dist-range@example.com");
        Project project = makeProject(user, "P");
        LocalDate start = LocalDate.now(ZONE).minusDays(5);
        LocalDate end = LocalDate.now(ZONE);
        makeEntry(user.getId(), project.getId(), start, 60);   // inclusive
        makeEntry(user.getId(), project.getId(), end, 60);     // inclusive
        makeEntry(user.getId(), project.getId(), start.minusDays(1), 999); // excluded
        makeEntry(user.getId(), project.getId(), end.plusDays(1), 999);    // excluded

        String body = fetchJson(token(user),
                "/api/v1/reports/project-distribution?start_date=" + start + "&end_date=" + end);
        JsonNode d = data(body);

        assertEquals(120, d.get("total_minutes").asLong());
        assertEquals(100.0, d.get("distribution").get(0).get("percentage").asDouble(), 0.001);
    }

    @Test
    void projectDistribution_startAfterEnd_returns400() throws Exception {
        User user = makeUser("report-dist-badrange@example.com");
        LocalDate today = LocalDate.now(ZONE);
        mockMvc.perform(get("/api/v1/reports/project-distribution")
                        .param("start_date", today.toString())
                        .param("end_date", today.minusDays(1).toString())
                        .header("Authorization", "Bearer " + token(user)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void projectDistribution_isolatesOtherUsersData() throws Exception {
        User userA = makeUser("report-dist-isoA@example.com");
        User userB = makeUser("report-dist-isoB@example.com");
        Project projectA = makeProject(userA, "A");
        Project projectB = makeProject(userB, "B");
        LocalDate start = LocalDate.now(ZONE).minusDays(5);
        LocalDate end = LocalDate.now(ZONE);
        makeEntry(userA.getId(), projectA.getId(), end, 60);
        makeEntry(userB.getId(), projectB.getId(), end, 300);

        String body = fetchJson(token(userA),
                "/api/v1/reports/project-distribution?start_date=" + start + "&end_date=" + end);
        JsonNode d = data(body);

        assertEquals(60, d.get("total_minutes").asLong());
        assertEquals(1, d.get("distribution").size());
        assertEquals("A", d.get("distribution").get(0).get("project_name").asText());
    }

    @Test
    void projectDistribution_requiresAuthentication() throws Exception {
        LocalDate today = LocalDate.now(ZONE);
        mockMvc.perform(get("/api/v1/reports/project-distribution")
                        .param("start_date", today.toString())
                        .param("end_date", today.toString()))
                .andExpect(status().isUnauthorized());
    }
}
