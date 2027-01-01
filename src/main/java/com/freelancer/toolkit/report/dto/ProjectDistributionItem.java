package com.freelancer.toolkit.report.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProjectDistributionItem {

    @JsonProperty("project_id")
    private UUID projectId;

    @JsonProperty("project_name")
    private String projectName;

    private long minutes;

    private double percentage;
}
