package com.freelancer.toolkit.client.service;

import com.freelancer.toolkit.client.dto.ClientCreateRequest;
import com.freelancer.toolkit.client.dto.ClientResponse;
import com.freelancer.toolkit.client.dto.ClientUpdateRequest;
import com.freelancer.toolkit.client.entity.Client;
import com.freelancer.toolkit.client.repository.ClientRepository;
import com.freelancer.toolkit.common.exception.BusinessException;
import com.freelancer.toolkit.common.response.PageResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ClientService {

    private final ClientRepository clientRepository;

    @Transactional
    public ClientResponse create(UUID userId, ClientCreateRequest request) {
        Client client = Client.builder()
                .userId(userId)
                .name(request.getName())
                .email(request.getEmail())
                .phone(request.getPhone())
                .address(request.getAddress())
                .notes(request.getNotes())
                .build();
        Client saved = clientRepository.saveAndFlush(client);
        return ClientResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResult<ClientResponse> list(UUID userId, int page, int size, String search) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage - 1, safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Page<Client> result;
        if (search != null && !search.isBlank()) {
            result = clientRepository.findByUserIdAndIsDeletedFalseAndNameContainingIgnoreCase(
                    userId, search.trim(), pageable);
        } else {
            result = clientRepository.findByUserIdAndIsDeletedFalse(userId, pageable);
        }

        return PageResult.of(
                result.getContent().stream().map(ClientResponse::from).toList(),
                result.getTotalElements(),
                safePage,
                safeSize);
    }

    @Transactional(readOnly = true)
    public ClientResponse getById(UUID userId, UUID id) {
        Client client = clientRepository.findByIdAndUserIdAndIsDeletedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Client not found"));
        return ClientResponse.from(client);
    }

    @Transactional
    public ClientResponse update(UUID userId, UUID id, ClientUpdateRequest request) {
        Client client = clientRepository.findByIdAndUserIdAndIsDeletedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Client not found"));

        if (request.getName() != null) {
            client.setName(request.getName());
        }
        if (request.getEmail() != null) {
            client.setEmail(request.getEmail());
        }
        if (request.getPhone() != null) {
            client.setPhone(request.getPhone());
        }
        if (request.getAddress() != null) {
            client.setAddress(request.getAddress());
        }
        if (request.getNotes() != null) {
            client.setNotes(request.getNotes());
        }

        Client saved = clientRepository.saveAndFlush(client);
        return ClientResponse.from(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        Client client = clientRepository.findByIdAndUserIdAndIsDeletedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Client not found"));
        client.setIsDeleted(true);
        clientRepository.save(client);
    }
}
