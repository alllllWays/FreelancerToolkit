package com.freelancer.toolkit.timeentry.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StartTimerRequest {

    @NotNull(message = "Project id is required")
    @JsonProperty("project_id")
    private UUID projectId;

    private String description;
}
