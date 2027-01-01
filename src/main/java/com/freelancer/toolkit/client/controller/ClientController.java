package com.freelancer.toolkit.client.controller;

import com.freelancer.toolkit.client.dto.ClientCreateRequest;
import com.freelancer.toolkit.client.dto.ClientResponse;
import com.freelancer.toolkit.client.dto.ClientUpdateRequest;
import com.freelancer.toolkit.client.service.ClientService;
import com.freelancer.toolkit.common.response.ApiResponse;
import com.freelancer.toolkit.common.response.PageResult;
import com.freelancer.toolkit.config.CurrentUserId;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/clients")
@RequiredArgsConstructor
public class ClientController {

    private final ClientService clientService;

    @PostMapping
    public ResponseEntity<ApiResponse<ClientResponse>> create(
            @Valid @RequestBody ClientCreateRequest request) {
        ClientResponse response = clientService.create(CurrentUserId.get(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success(201, "Client created", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResult<ClientResponse>>> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String search) {
        PageResult<ClientResponse> result = clientService.list(CurrentUserId.get(), page, size, search);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ClientResponse>> getById(@PathVariable UUID id) {
        ClientResponse response = clientService.getById(CurrentUserId.get(), id);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse<ClientResponse>> update(
            @PathVariable UUID id,
            @Valid @RequestBody ClientUpdateRequest request) {
        ClientResponse response = clientService.update(CurrentUserId.get(), id, request);
        return ResponseEntity.ok(ApiResponse.success(response));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable UUID id) {
        clientService.delete(CurrentUserId.get(), id);
        return ResponseEntity.ok(ApiResponse.success(200, "Client deleted", null));
    }
}
