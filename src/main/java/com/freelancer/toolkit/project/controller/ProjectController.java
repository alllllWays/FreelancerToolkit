package com.freelancer.toolkit.project.controller;

import com.freelancer.toolkit.common.response.ApiResponse;
import com.freelancer.toolkit.common.response.PageResult;
import com.freelancer.toolkit.config.CurrentUserId;
import com.freelancer.toolkit.project.dto.*;
import com.freelancer.toolkit.project.service.ProjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @PostMapping
    public ResponseEntity<ApiResponse<ProjectResponse>> create(
            @Valid @RequestBody ProjectCreateRequest request) {
        ProjectResponse response = projectService.create(CurrentUserId.get(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "Project created", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResult<ProjectResponse>>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(name = "client_id", required = false) UUID clientId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search) {
        PageResult<ProjectResponse> result =
                projectService.list(CurrentUserId.get(), page, size, clientId, status, search);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectResponse>> getById(@PathVariable UUID id) {
        ProjectResponse response = projectService.getById(CurrentUserId.get(), id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ProjectResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody ProjectUpdateRequest request) {
        ProjectResponse response = projectService.update(CurrentUserId.get(), id, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ProjectResponse>> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ProjectStatusUpdateRequest request) {
        ProjectResponse response = projectService.updateStatus(CurrentUserId.get(), id, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> archive(@PathVariable UUID id) {
        projectService.archive(CurrentUserId.get(), id);
        return ResponseEntity.ok(ApiResponse.success(200, "Project archived", null));
    }
}
