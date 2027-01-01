package com.freelancer.toolkit.timeentry.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * 手动录入时间记录。end_time 必须非空（禁止创建"进行中"语义的手动记录）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ManualTimeEntryRequest {

    @NotNull(message = "Project id is required")
    @JsonProperty("project_id")
    private UUID projectId;

    @NotNull(message = "Start time is required")
    @JsonProperty("start_time")
    private OffsetDateTime startTime;

    @NotNull(message = "End time is required")
    @JsonProperty("end_time")
    private OffsetDateTime endTime;

    private String description;
}
