package com.freelancer.toolkit.project.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.freelancer.toolkit.project.entity.Project;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectResponse {

    private UUID id;
    private String name;

    @JsonProperty("client_id")
    private UUID clientId;

    @JsonProperty("client_name")
    private String clientName;

    private String description;
    private String status;
    private BigDecimal budget;
    private LocalDate deadline;

    @JsonProperty("total_minutes")
    private Long totalMinutes;

    @JsonProperty("created_at")
    private OffsetDateTime createdAt;

    @JsonProperty("updated_at")
    private OffsetDateTime updatedAt;

    public static ProjectResponse from(Project project) {
        return ProjectResponse.builder()
                .id(project.getId())
                .name(project.getName())
                .clientId(project.getClientId())
                .description(project.getDescription())
                .status(project.getStatus().name())
                .budget(project.getBudget())
                .deadline(project.getDeadline())
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }
}
