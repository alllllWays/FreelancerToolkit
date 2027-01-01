package com.freelancer.toolkit.timeentry.repository;

import com.freelancer.toolkit.timeentry.entity.TimeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TimeEntryRepository extends JpaRepository<TimeEntry, UUID>, JpaSpecificationExecutor<TimeEntry> {

    Optional<TimeEntry> findByIdAndUserId(UUID id, UUID userId);

    List<TimeEntry> findByUserIdAndEndTimeIsNull(UUID userId);

    boolean existsByUserIdAndEndTimeIsNull(UUID userId);

    /**
     * 报表：取某用户在 [from, to) 区间内所有已完成（end_time 非空）记录。
     * 聚合在 Service 层用 Java 完成，避免 DB 端 TIMESTAMPTZ→DATE 的会话时区不确定性。
     */
    @Query("SELECT t FROM TimeEntry t WHERE t.userId = :userId AND t.endTime IS NOT NULL " +
            "AND t.startTime >= :from AND t.startTime < :to")
    List<TimeEntry> findCompletedBetween(@Param("userId") UUID userId,
                                         @Param("from") OffsetDateTime from,
                                         @Param("to") OffsetDateTime to);
}
