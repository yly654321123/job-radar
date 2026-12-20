package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ApplicationEvent {
    private Long id;
    private Long applicationId;
    private String fromStage;
    private String toStage;
    private String note;
    private LocalDateTime happenedAt;
}
