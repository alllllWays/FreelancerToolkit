package com.freelancer.toolkit.timeentry.repository;

import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimeEntryRepository extends JpaRepository<TimeEntry, UUID>, JpaSpecificationExecutor<TimeEntry> {

    Optional<TimeEntry> findByIdAndUserId(UUID id, UUID userId);

    List<TimeEntry> findByUserIdAndEndTimeIsNull(UUID userId);

    boolean existsByUserIdAndEndTimeIsNull(UUID userId);
}
