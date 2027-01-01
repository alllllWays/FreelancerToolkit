package com.freelancer.toolkit.project.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * 更新基本信息（不含状态，状态走单独的状态流转接口）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectUpdateRequest {

    @Size(min = 1, max = 300, message = "Name must be between 1 and 300 characters")
    private String name;

    @JsonProperty("client_id")
    private UUID clientId;

    private String description;

    @DecimalMin(value = "0.0", message = "Budget must be >= 0")
    private BigDecimal budget;

    private LocalDate deadline;
}
