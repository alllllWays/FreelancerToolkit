package com.freelancer.toolkit.report.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkHoursReportResponse {

    @JsonProperty("total_minutes")
    private long totalMinutes;

    @JsonProperty("total_hours")
    private double totalHours;

    @JsonProperty("daily_stats")
    private List<DailyStat> dailyStats;
}
