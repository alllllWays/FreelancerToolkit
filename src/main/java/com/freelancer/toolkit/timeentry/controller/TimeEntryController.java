package com.freelancer.toolkit.timeentry.controller;

import com.freelancer.toolkit.common.response.ApiResponse;
import com.freelancer.toolkit.config.CurrentUserId;
import com.freelancer.toolkit.timeentry.dto.StartTimerRequest;
import com.freelancer.toolkit.timeentry.dto.TimeEntryResponse;
import com.freelancer.toolkit.timeentry.service.TimeEntryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
}
