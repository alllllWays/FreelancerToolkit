package com.freelancer.toolkit.project.service;

import com.freelancer.toolkit.client.entity.Client;
import com.freelancer.toolkit.client.repository.ClientRepository;
import com.freelancer.toolkit.common.exception.BusinessException;
import com.freelancer.toolkit.common.response.PageResult;
import com.freelancer.toolkit.project.dto.*;
import com.freelancer.toolkit.project.entity.Project;
import com.freelancer.toolkit.project.entity.ProjectStatus;
import com.freelancer.toolkit.project.repository.ProjectRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ClientRepository clientRepository;

    @Transactional
    public ProjectResponse create(UUID userId, ProjectCreateRequest request) {
        validateClientOwnership(userId, request.getClientId());

        Project project = Project.builder()
                .userId(userId)
                .clientId(request.getClientId())
                .name(request.getName())
                .description(request.getDescription())
                .status(request.getStatus() != null ? request.getStatus() : ProjectStatus.ACTIVE)
                .budget(request.getBudget())
                .deadline(request.getDeadline())
                .build();
        Project saved = projectRepository.saveAndFlush(project);
        String clientName = saved.getClientId() != null
                ? clientRepository.findByIdAndUserIdAndIsDeletedFalse(saved.getClientId(), userId)
                    .map(Client::getName).orElse(null)
                : null;
        return toResponse(saved, clientName, 0L);
    }

    @Transactional(readOnly = true)
    public PageResult<ProjectResponse> list(UUID userId, int page, int size,
                                            UUID clientId, String status, String search) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        Pageable pageable = PageRequest.of(safePage - 1, safeSize,
                Sort.by(Sort.Direction.DESC, "createdAt"));

        Specification<Project> spec = buildSpec(userId, clientId, status, search);
        Page<Project> result = projectRepository.findAll(spec, pageable);

        // 批量取 client_name，避免 N+1
        List<Project> content = result.getContent();
        Map<UUID, String> clientNames = loadClientNames(userId, content);

        List<ProjectResponse> items = content.stream()
                .map(p -> toResponse(p,
                        p.getClientId() != null ? clientNames.get(p.getClientId()) : null,
                        null))
                .toList();

        return PageResult.of(items, result.getTotalElements(), safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public ProjectResponse getById(UUID userId, UUID id) {
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));

        String clientName = null;
        if (project.getClientId() != null) {
            clientName = clientRepository.findByIdAndUserIdAndIsDeletedFalse(project.getClientId(), userId)
                    .map(Client::getName)
                    .orElse(null);
        }
        long totalMinutes = projectRepository.sumCompletedMinutesByProject(id, userId);
        return toResponse(project, clientName, totalMinutes);
    }

    @Transactional
    public ProjectResponse update(UUID userId, UUID id, ProjectUpdateRequest request) {
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));

        if (request.getClientId() != null) {
            validateClientOwnership(userId, request.getClientId());
            project.setClientId(request.getClientId());
        }
        if (request.getName() != null) {
            project.setName(request.getName());
        }
        if (request.getDescription() != null) {
            project.setDescription(request.getDescription());
        }
        if (request.getBudget() != null) {
            project.setBudget(request.getBudget());
        }
        if (request.getDeadline() != null) {
            project.setDeadline(request.getDeadline());
        }

        Project saved = projectRepository.saveAndFlush(project);
        String clientName = saved.getClientId() != null
                ? clientRepository.findByIdAndUserIdAndIsDeletedFalse(saved.getClientId(), userId)
                    .map(Client::getName).orElse(null)
                : null;
        long totalMinutes = projectRepository.sumCompletedMinutesByProject(id, userId);
        return toResponse(saved, clientName, totalMinutes);
    }

    @Transactional
    public ProjectResponse updateStatus(UUID userId, UUID id, ProjectStatusUpdateRequest request) {
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));

        ProjectStatus current = project.getStatus();
        ProjectStatus target = request.getStatus();

        if (!current.canTransitionTo(target)) {
            throw new BusinessException(409,
                    String.format("Invalid status transition from %s to %s", current, target));
        }

        project.setStatus(target);
        Project saved = projectRepository.saveAndFlush(project);

        String clientName = saved.getClientId() != null
                ? clientRepository.findByIdAndUserIdAndIsDeletedFalse(saved.getClientId(), userId)
                    .map(Client::getName).orElse(null)
                : null;
        long totalMinutes = projectRepository.sumCompletedMinutesByProject(id, userId);
        return toResponse(saved, clientName, totalMinutes);
    }

    @Transactional
    public void archive(UUID userId, UUID id) {
        Project project = projectRepository.findByIdAndUserIdAndIsArchivedFalse(id, userId)
                .orElseThrow(() -> new BusinessException(404, "Project not found"));
        project.setIsArchived(true);
        projectRepository.save(project);
    }

    // ---------- helpers ----------

    private void validateClientOwnership(UUID userId, UUID clientId) {
        if (clientId == null) {
            return;
        }
        if (!clientRepository.existsByIdAndUserId(clientId, userId)) {
            // 跨用户或不存在的 client 一律 400（PRD: 若传必须属于当前用户，否则 400）
            throw new BusinessException(400, "Client does not belong to current user");
        }
    }

    private Map<UUID, String> loadClientNames(UUID userId, List<Project> projects) {
        List<UUID> clientIds = projects.stream()
                .map(Project::getClientId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        if (clientIds.isEmpty()) {
            return Map.of();
        }
        return clientRepository.findAllById(clientIds).stream()
                .filter(c -> c.getUserId().equals(userId))
                .collect(Collectors.toMap(Client::getId, Client::getName, (a, b) -> a));
    }

    private Specification<Project> buildSpec(UUID userId, UUID clientId, String status, String search) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("userId"), userId));
            predicates.add(cb.isFalse(root.get("isArchived")));

            if (clientId != null) {
                predicates.add(cb.equal(root.get("clientId"), clientId));
            }
            if (status != null && !status.isBlank()) {
                ProjectStatus statusEnum;
                try {
                    statusEnum = ProjectStatus.valueOf(status.trim().toUpperCase());
                } catch (IllegalArgumentException e) {
                    throw new BusinessException(400, "Invalid status filter value");
                }
                predicates.add(cb.equal(root.get("status"), statusEnum));
            }
            if (search != null && !search.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("name")),
                        "%" + search.trim().toLowerCase() + "%"));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private ProjectResponse toResponse(Project project, String clientName, Long totalMinutes) {
        ProjectResponse resp = ProjectResponse.from(project);
        resp.setClientName(clientName);
        resp.setTotalMinutes(totalMinutes);
        return resp;
    }
}
