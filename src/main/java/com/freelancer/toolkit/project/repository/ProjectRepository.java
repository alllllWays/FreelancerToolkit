package com.freelancer.toolkit.project.repository;

import com.freelancer.toolkit.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID>, JpaSpecificationExecutor<Project> {

    Optional<Project> findByIdAndUserIdAndIsArchivedFalse(UUID id, UUID userId);

    boolean existsByIdAndUserId(UUID id, UUID userId);

    /**
     * 汇总某项目已完成时间记录的分钟数（end_time 非空）。
     */
    @Query("SELECT COALESCE(SUM(t.durationMinutes), 0) FROM TimeEntry t " +
            "WHERE t.projectId = :projectId AND t.userId = :userId AND t.endTime IS NOT NULL")
    long sumCompletedMinutesByProject(@Param("projectId") UUID projectId, @Param("userId") UUID userId);
}
