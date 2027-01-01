package com.freelancer.toolkit.project.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.freelancer.toolkit.project.entity.ProjectStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectCreateRequest {

    @NotBlank(message = "Name is required")
    @Size(min = 1, max = 300, message = "Name must be between 1 and 300 characters")
    private String name;

    @JsonProperty("client_id")
    private UUID clientId;

    private String description;

    @Builder.Default
    private ProjectStatus status = ProjectStatus.ACTIVE;

    @DecimalMin(value = "0.0", message = "Budget must be >= 0")
    private BigDecimal budget;

    private LocalDate deadline;
}
