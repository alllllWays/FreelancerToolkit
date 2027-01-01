package com.freelancer.toolkit.project.entity;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum ProjectStatus {
    ACTIVE,
    PAUSED,
    COMPLETED,
    CANCELLED;

    // 状态机：当前状态 -> 允许流转到的目标状态集合
    private static final Map<ProjectStatus, Set<ProjectStatus>> TRANSITIONS = Map.of(
            ACTIVE, EnumSet.of(PAUSED, COMPLETED, CANCELLED),
            PAUSED, EnumSet.of(ACTIVE, COMPLETED, CANCELLED),
            COMPLETED, EnumSet.noneOf(ProjectStatus.class),
            CANCELLED, EnumSet.noneOf(ProjectStatus.class)
    );

    /**
     * 判断能否从当前状态流转到目标状态。
     * COMPLETED / CANCELLED 为终态，不可再变更。
     */
    public boolean canTransitionTo(ProjectStatus target) {
        return target != null && TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED;
    }
}
