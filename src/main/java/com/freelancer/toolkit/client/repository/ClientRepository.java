package com.freelancer.toolkit.client.repository;

import com.freelancer.toolkit.client.entity.Client;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ClientRepository extends JpaRepository<Client, UUID> {

    Page<Client> findByUserIdAndIsDeletedFalse(UUID userId, Pageable pageable);

    Page<Client> findByUserIdAndIsDeletedFalseAndNameContainingIgnoreCase(
            UUID userId, String name, Pageable pageable);

    Optional<Client> findByIdAndUserIdAndIsDeletedFalse(UUID id, UUID userId);

    boolean existsByIdAndUserId(UUID id, UUID userId);
}
