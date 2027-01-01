package com.freelancer.toolkit.project.dto;

import com.freelancer.toolkit.project.entity.ProjectStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectStatusUpdateRequest {

    @NotNull(message = "Status is required")
    private ProjectStatus status;
}
