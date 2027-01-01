package com.freelancer.toolkit.timeentry.service;

import com.freelancer.toolkit.common.exception.BusinessException;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import com.freelancer.toolkit.timeentry.dto.StartTimerRequest;
import com.freelancer.toolkit.timeentry.dto.TimeEntryResponse;
import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import com.freelancer.toolkit.timeentry.repository.TimeEntryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TimeEntryService {

    private final TimeEntryRepository timeEntryRepository;
    private final ProjectRepository projectRepository;

    /**
     * 开始计时。同一用户同时只允许一条进行中记录（end_time IS NULL）。
     * start_time 由服务端生成，不信任客户端时钟。
     */
    @Transactional
    public TimeEntryResponse start(UUID userId, StartTimerRequest request) {
        // project 必须属于当前用户
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(
                        request.getProjectId(), userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));

        // 已有进行中记录 -> 409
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

        // 已停止（幂等保护）-> 409
        if (entry.getEndTime() != null) {
            throw new BusinessException(409, "Timer already stopped");
        }

        OffsetDateTime now = OffsetDateTime.now();
        entry.setEndTime(now);

        // 向上取整分钟，至少 1 分钟
        long seconds = Duration.between(entry.getStartTime(), now).getSeconds();
        long minutes = (long) Math.ceil(seconds / 60.0);
        if (minutes < 1) {
            minutes = 1;
        }
        entry.setDurationMinutes((int) minutes);

        TimeEntry saved = timeEntryRepository.saveAndFlush(entry);

        TimeEntryResponse resp = TimeEntryResponse.from(saved);
        projectRepository.findByIdAndUserIdAndIsArchivedFalse(saved.getProjectId(), userId)
                .ifPresent(p -> resp.setProjectName(p.getName()));
        return resp;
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
        TimeEntry entry = running.get(0);
        TimeEntryResponse resp = TimeEntryResponse.from(entry);
        projectRepository.findByIdAndUserIdAndIsArchivedFalse(entry.getProjectId(), userId)
                .ifPresent(p -> resp.setProjectName(p.getName()));
        return resp;
    }
}
