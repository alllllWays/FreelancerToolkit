package com.freelancer.toolkit.timeentry.controller;

import com.freelancer.toolkit.common.response.ApiResponse;
import com.freelancer.toolkit.common.response.PageResult;
import com.freelancer.toolkit.config.CurrentUserId;
import com.freelancer.toolkit.timeentry.dto.*;
import com.freelancer.toolkit.timeentry.service.TimeEntryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/time-entries")
@RequiredArgsConstructor
public class TimeEntryController {

    private final TimeEntryService timeEntryService;

    @PostMapping("/start")
    public ResponseEntity<ApiResponse<TimeEntryResponse>> start(
            @Valid @RequestBody StartTimerRequest request) {
        TimeEntryResponse response = timeEntryService.start(CurrentUserId.get(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "Timer started", response));
    }

    @PostMapping("/{id}/stop")
    public ResponseEntity<ApiResponse<TimeEntryResponse>> stop(@PathVariable UUID id) {
        TimeEntryResponse response = timeEntryService.stop(CurrentUserId.get(), id);
        return ResponseEntity.ok(ApiResponse.success(200, "Timer stopped", response));
    }

    @GetMapping("/running")
    public ResponseEntity<ApiResponse<TimeEntryResponse>> running() {
        TimeEntryResponse response = timeEntryService.running(CurrentUserId.get());
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<TimeEntryResponse>> createManual(
            @Valid @RequestBody ManualTimeEntryRequest request) {
        TimeEntryResponse response = timeEntryService.createManual(CurrentUserId.get(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "Time entry created", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResult<TimeEntryResponse>>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(name = "project_id", required = false) UUID projectId,
            @RequestParam(name = "start_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(name = "end_date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        PageResult<TimeEntryResponse> result = timeEntryService.list(
                CurrentUserId.get(), page, size, projectId, startDate, endDate);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<TimeEntryResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody TimeEntryUpdateRequest request) {
        TimeEntryResponse response = timeEntryService.update(CurrentUserId.get(), id, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        timeEntryService.delete(CurrentUserId.get(), id);
        return ResponseEntity.ok(ApiResponse.success(200, "Time entry deleted", null));
    }
}
