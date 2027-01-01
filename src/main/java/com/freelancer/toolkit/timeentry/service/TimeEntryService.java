package com.freelancer.toolkit.timeentry.service;

import com.freelancer.toolkit.common.exception.BusinessException;
import com.freelancer.toolkit.common.response.PageResult;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import com.freelancer.toolkit.timeentry.dto.*;
import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import com.freelancer.toolkit.timeentry.repository.TimeEntryRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TimeEntryService {

    private static final long MAX_MANUAL_DURATION_HOURS = 24;
    private static final long START_FUTURE_TOLERANCE_MINUTES = 5;

    private final TimeEntryRepository timeEntryRepository;
    private final ProjectRepository projectRepository;

    /**
     * 开始计时。同一用户同时只允许一条进行中记录（end_time IS NULL）。
     * start_time 由服务端生成，不信任客户端时钟。
     */
    @Transactional
    public TimeEntryResponse start(UUID userId, StartTimerRequest request) {
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(
                        request.getProjectId(), userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));

        if (timeEntryRepository.existsByUserIdAndEndTimeIsNull(userId)) {
            throw new BusinessException(409, "A timer is already running");
        }

        TimeEntry entry = TimeEntry.builder()
                .userId(userId)
                .projectId(request.getProjectId())
                .startTime(OffsetDateTime.now())
                .endTime(null)
                .durationMinutes(null)
                .description(request.getDescription())
                .build();
        TimeEntry saved = timeEntryRepository.saveAndFlush(entry);

        TimeEntryResponse resp = TimeEntryResponse.from(saved);
        resp.setProjectName(project.getName());
        return resp;
    }

    /**
     * 停止计时。写 end_time=now，duration_minutes=向上取整分钟且 >=1。
     * 重复 stop（记录已完成）返回 409。
     */
    @Transactional
    public TimeEntryResponse stop(UUID userId, UUID id) {
        TimeEntry entry = timeEntryRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Time entry not found"));

        if (entry.getEndTime() != null) {
            throw new BusinessException(409, "Timer already stopped");
        }

        OffsetDateTime now = OffsetDateTime.now();
        entry.setEndTime(now);
        entry.setDurationMinutes(calcDurationMinutes(entry.getStartTime(), now));

        TimeEntry saved = timeEntryRepository.saveAndFlush(entry);
        return withProjectName(saved, userId);
    }

    /**
     * 当前进行中记录（无则返回 null）。
     */
    @Transactional(readOnly = true)
    public TimeEntryResponse running(UUID userId) {
        List<TimeEntry> running = timeEntryRepository.findByUserIdAndEndTimeIsNull(userId);
        if (running.isEmpty()) {
            return null;
        }
        return withProjectName(running.get(0), userId);
    }

    /**
     * 手动录入时间记录。校验：end>start、时长<=24h、start 不得晚于 now+5min、end_time 非空。
     */
    @Transactional
    public TimeEntryResponse createManual(UUID userId, ManualTimeEntryRequest request) {
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(
                        request.getProjectId(), userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));

        validateManualTimeRange(request.getStartTime(), request.getEndTime());

        TimeEntry entry = TimeEntry.builder()
                .userId(userId)
                .projectId(request.getProjectId())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .durationMinutes(calcDurationMinutes(request.getStartTime(), request.getEndTime()))
                .description(request.getDescription())
                .build();
        TimeEntry saved = timeEntryRepository.saveAndFlush(entry);

        TimeEntryResponse resp = TimeEntryResponse.from(saved);
        resp.setProjectName(project.getName());
        return resp;
    }

    /**
     * 列表：支持 project_id、start_date/end_date 筛选 + 分页；仅返回本人记录。
     */
    @Transactional(readOnly = true)
    public PageResult<TimeEntryResponse> list(UUID userId, int page, int size,
                                              UUID projectId, LocalDate startDate, LocalDate endDate) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage - 1, safeSize,
                Sort.by(Sort.Direction.DESC, "startTime"));

        Specification<TimeEntry> spec = buildSpec(userId, projectId, startDate, endDate);
        Page<TimeEntry> result = timeEntryRepository.findAll(spec, pageable);

        Map<UUID, String> projectNames = loadProjectNames(userId, result.getContent());
        List<TimeEntryResponse> items = result.getContent().stream()
                .map(e -> {
                    TimeEntryResponse resp = TimeEntryResponse.from(e);
                    resp.setProjectName(projectNames.get(e.getProjectId()));
                    return resp;
                })
                .toList();

        return PageResult.of(items, result.getTotalElements(), safePage, safeSize);
    }

    /**
     * 编辑（仅已完成记录）。重新校验时间范围。
     */
    @Transactional
    public TimeEntryResponse update(UUID userId, UUID id, TimeEntryUpdateRequest request) {
        TimeEntry entry = timeEntryRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Time entry not found"));

        if (entry.getEndTime() == null) {
            throw new BusinessException(409, "Cannot edit a running timer; stop it first");
        }

        OffsetDateTime newStart = request.getStartTime() != null ? request.getStartTime() : entry.getStartTime();
        OffsetDateTime newEnd = request.getEndTime() != null ? request.getEndTime() : entry.getEndTime();

        validateManualTimeRange(newStart, newEnd);

        entry.setStartTime(newStart);
        entry.setEndTime(newEnd);
        entry.setDurationMinutes(calcDurationMinutes(newStart, newEnd));
        if (request.getDescription() != null) {
            entry.setDescription(request.getDescription());
        }

        TimeEntry saved = timeEntryRepository.saveAndFlush(entry);
        return withProjectName(saved, userId);
    }

    /**
     * 删除（仅限本人记录）。
     */
    @Transactional
    public void delete(UUID userId, UUID id) {
        TimeEntry entry = timeEntryRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Time entry not found"));
        timeEntryRepository.delete(entry);
    }

    // ---------- helpers ----------

    private void validateManualTimeRange(OffsetDateTime start, OffsetDateTime end) {
        if (!end.isAfter(start)) {
            throw new BusinessException(400, "End time must be after start time");
        }
        Duration duration = Duration.between(start, end);
        if (duration.toHours() > MAX_MANUAL_DURATION_HOURS
                || (duration.toHours() == MAX_MANUAL_DURATION_HOURS && duration.toMinutesPart() > 0)) {
            throw new BusinessException(400, "Duration must not exceed 24 hours");
        }
        OffsetDateTime maxStart = OffsetDateTime.now().plusMinutes(START_FUTURE_TOLERANCE_MINUTES);
        if (start.isAfter(maxStart)) {
            throw new BusinessException(400, "Start time must not be in the future");
        }
    }

    private int calcDurationMinutes(OffsetDateTime start, OffsetDateTime end) {
        long seconds = Duration.between(start, end).getSeconds();
        long minutes = (long) Math.ceil(seconds / 60.0);
        return (int) Math.max(minutes, 1);
    }

    private Map<UUID, String> loadProjectNames(UUID userId, List<TimeEntry> entries) {
        List<UUID> projectIds = entries.stream()
                .map(TimeEntry::getProjectId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (projectIds.isEmpty()) {
            return Map.of();
        }
        return projectRepository.findAllById(projectIds).stream()
                .filter(p -> p.getUserId().equals(userId))
                .collect(Collectors.toMap(Project::getId, Project::getName, (a, b) -> a));
    }

    private TimeEntryResponse withProjectName(TimeEntry entry, UUID userId) {
        TimeEntryResponse resp = TimeEntryResponse.from(entry);
        projectRepository.findByIdAndUserIdAndIsArchivedFalse(entry.getProjectId(), userId)
                .ifPresent(p -> resp.setProjectName(p.getName()));
        return resp;
    }

    private Specification<TimeEntry> buildSpec(UUID userId, UUID projectId,
                                               LocalDate startDate, LocalDate endDate) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));

            if (projectId != null) {
                predicates.add(cb.equal(root.get("projectId"), projectId));
            }
            if (startDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startTime"),
                        startDate.atStartOfDay().atOffset(OffsetDateTime.now().getOffset())));
            }
            if (endDate != null) {
                predicates.add(cb.lessThan(root.get("startTime"),
                        endDate.plusDays(1).atStartOfDay().atOffset(OffsetDateTime.now().getOffset())));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
