package com.freelancer.toolkit.timeentry.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TimeEntryResponse {

    private UUID id;

    @JsonProperty("project_id")
    private UUID projectId;

    @JsonProperty("project_name")
    private String projectName;

    @JsonProperty("start_time")
    private OffsetDateTime startTime;

    @JsonProperty("end_time")
    private OffsetDateTime endTime;

    @JsonProperty("duration_minutes")
    private Integer durationMinutes;

    private String description;

    @JsonProperty("created_at")
    private OffsetDateTime createdAt;

    public static TimeEntryResponse from(TimeEntry entry) {
        return TimeEntryResponse.builder()
                .id(entry.getId())
                .projectId(entry.getProjectId())
                .startTime(entry.getStartTime())
                .endTime(entry.getEndTime())
                .durationMinutes(entry.getDurationMinutes())
                .description(entry.getDescription())
                .createdAt(entry.getCreatedAt())
                .build();
    }
}
