package com.freelancer.toolkit.timeentry.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * 编辑已完成的时间记录（部分字段可选）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TimeEntryUpdateRequest {

    @JsonProperty("start_time")
    private OffsetDateTime startTime;

    @JsonProperty("end_time")
    private OffsetDateTime endTime;

    private String description;
}
