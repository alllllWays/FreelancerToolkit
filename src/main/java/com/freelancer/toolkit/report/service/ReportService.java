package com.freelancer.toolkit.report.service;

import com.freelancer.toolkit.common.exception.BusinessException;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import com.freelancer.toolkit.report.dto.DailyStat;
import com.freelancer.toolkit.report.dto.ProjectDistributionItem;
import com.freelancer.toolkit.report.dto.ProjectDistributionResponse;
import com.freelancer.toolkit.report.dto.WorkHoursReportResponse;
import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import com.freelancer.toolkit.timeentry.repository.TimeEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 报表统计。所有查询强制 user_id 隔离；只统计已完成（end_time 非空）的时间记录。
 */
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final String UNKNOWN_PROJECT_NAME = "Unknown Project";

    /** 百分比分配的最小单位：0.1%，100.0% 即 1000 份。 */
    private static final long PERCENT_TENTHS_TOTAL = 1000L;

    private final TimeEntryRepository timeEntryRepository;
    private final ProjectRepository projectRepository;

    /**
     * 工时统计：按自然周（周一起）或自然月聚合，返回每日明细与合计。
     * 无数据时返回空数组与 0，不抛异常。
     */
    @Transactional(readOnly = true)
    public WorkHoursReportResponse workHours(UUID userId, String period) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);

        LocalDate from;
        LocalDate toExclusive;
        String normalized = period == null ? "" : period.trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "week" -> {
                from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                toExclusive = from.plusWeeks(1);
            }
            case "month" -> {
                from = today.withDayOfMonth(1);
                toExclusive = from.plusMonths(1);
            }
            default -> throw new BusinessException(400, "Invalid period: must be 'week' or 'month'");
        }

        List<TimeEntry> entries = timeEntryRepository.findCompletedBetween(
                userId,
                toOffset(from, zone),
                toOffset(toExclusive, zone));

        // TreeMap 保证 daily_stats 按日期升序
        Map<LocalDate, Long> minutesByDay = new TreeMap<>();
        long totalMinutes = 0;
        for (TimeEntry entry : entries) {
            int minutes = nullToZero(entry.getDurationMinutes());
            LocalDate day = entry.getStartTime().atZoneSameInstant(zone).toLocalDate();
            minutesByDay.merge(day, (long) minutes, Long::sum);
            totalMinutes += minutes;
        }

        List<DailyStat> dailyStats = minutesByDay.entrySet().stream()
                .map(e -> DailyStat.builder()
                        .date(e.getKey())
                        .minutes(e.getValue())
                        .hours(toHours(e.getValue()))
                        .build())
                .toList();

        return WorkHoursReportResponse.builder()
                .totalMinutes(totalMinutes)
                .totalHours(toHours(totalMinutes))
                .dailyStats(dailyStats)
                .build();
    }

    /**
     * 项目工时分布：指定日期区间（含首尾）内各项目分钟数与占比。
     * 占比用最大余额法分配，合计恰为 100.0。无数据返回空数组与 0。
     */
    @Transactional(readOnly = true)
    public ProjectDistributionResponse projectDistribution(UUID userId,
                                                           LocalDate startDate,
                                                           LocalDate endDate) {
        if (startDate.isAfter(endDate)) {
            throw new BusinessException(400, "start_date must not be after end_date");
        }

        ZoneId zone = ZoneId.systemDefault();
        List<TimeEntry> entries = timeEntryRepository.findCompletedBetween(
                userId,
                toOffset(startDate, zone),
                toOffset(endDate.plusDays(1), zone));

        Map<UUID, Long> minutesByProject = new LinkedHashMap<>();
        long totalMinutes = 0;
        for (TimeEntry entry : entries) {
            int minutes = nullToZero(entry.getDurationMinutes());
            minutesByProject.merge(entry.getProjectId(), (long) minutes, Long::sum);
            totalMinutes += minutes;
        }

        if (totalMinutes == 0 || minutesByProject.isEmpty()) {
            return ProjectDistributionResponse.builder()
                    .totalMinutes(0L)
                    .distribution(List.of())
                    .build();
        }

        // 按分钟数降序，并列时保持插入顺序稳定
        List<Map.Entry<UUID, Long>> ranked = minutesByProject.entrySet().stream()
                .sorted(Map.Entry.<UUID, Long>comparingByValue().reversed())
                .toList();

        long[] minutes = new long[ranked.size()];
        for (int i = 0; i < ranked.size(); i++) {
            minutes[i] = ranked.get(i).getValue();
        }
        double[] percentages = distributePercentages(minutes, totalMinutes);

        // 用 findAllById（而非排除已归档）：历史报表需保留已归档项目的名称
        Map<UUID, String> projectNames = loadProjectNames(userId, minutesByProject.keySet());

        List<ProjectDistributionItem> distribution = new ArrayList<>(ranked.size());
        for (int i = 0; i < ranked.size(); i++) {
            UUID projectId = ranked.get(i).getKey();
            distribution.add(ProjectDistributionItem.builder()
                    .projectId(projectId)
                    .projectName(projectNames.getOrDefault(projectId, UNKNOWN_PROJECT_NAME))
                    .minutes(ranked.get(i).getValue())
                    .percentage(percentages[i])
                    .build());
        }

        return ProjectDistributionResponse.builder()
                .totalMinutes(totalMinutes)
                .distribution(distribution)
                .build();
    }

    // ---------- helpers ----------

    /**
     * 最大余额法（Hamilton）：把 PERCENT_TENTHS_TOTAL 份 0.1% 精确分给各项，
     * 使百分比合计恰为 100.0，避免逐项四舍五入的累积误差。
     */
    private double[] distributePercentages(long[] minutes, long totalMinutes) {
        int n = minutes.length;
        long[] tenths = new long[n];
        double[] remainders = new double[n];
        long assigned = 0;

        for (int i = 0; i < n; i++) {
            double exact = minutes[i] * (double) PERCENT_TENTHS_TOTAL / totalMinutes;
            tenths[i] = (long) Math.floor(exact);
            remainders[i] = exact - tenths[i];
            assigned += tenths[i];
        }

        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            order[i] = i;
        }
        // 余额大者优先获得剩余的 0.1%
        Arrays.sort(order, (a, b) -> Double.compare(remainders[b], remainders[a]));

        long leftover = PERCENT_TENTHS_TOTAL - assigned;
        for (int k = 0; k < leftover && k < n; k++) {
            tenths[order[k]] += 1;
        }

        double[] result = new double[n];
        for (int i = 0; i < n; i++) {
            result[i] = tenths[i] / 10.0;
        }
        return result;
    }

    private Map<UUID, String> loadProjectNames(UUID userId, Set<UUID> projectIds) {
        if (projectIds.isEmpty()) {
            return Map.of();
        }
        return projectRepository.findAllById(projectIds).stream()
                .filter(p -> p.getUserId().equals(userId))
                .collect(Collectors.toMap(Project::getId, Project::getName, (a, b) -> a));
    }

    private OffsetDateTime toOffset(LocalDate date, ZoneId zone) {
        return date.atStartOfDay(zone).toOffsetDateTime();
    }

    private double toHours(long minutes) {
        return BigDecimal.valueOf(minutes)
                .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private int nullToZero(Integer value) {
        return value == null ? 0 : value;
    }
}
