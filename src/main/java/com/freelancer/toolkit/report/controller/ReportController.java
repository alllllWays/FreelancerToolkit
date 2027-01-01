package com.freelancer.toolkit.report.controller;

import com.freelancer.toolkit.common.response.ApiResponse;
import com.freelancer.toolkit.config.CurrentUserId;
import com.freelancer.toolkit.report.dto.ProjectDistributionResponse;
import com.freelancer.toolkit.report.dto.WorkHoursReportResponse;
import com.freelancer.toolkit.report.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/work-hours")
    public ResponseEntity<ApiResponse<WorkHoursReportResponse>> workHours(
            @RequestParam String period) {
        WorkHoursReportResponse response = reportService.workHours(CurrentUserId.get(), period);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @GetMapping("/project-distribution")
    public ResponseEntity<ApiResponse<ProjectDistributionResponse>> projectDistribution(
            @RequestParam(name = "start_date")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "end_date")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        ProjectDistributionResponse response = reportService.projectDistribution(
                CurrentUserId.get(), startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(response));
    }
}
