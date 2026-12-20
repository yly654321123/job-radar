package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Interview {
    private Long id;
    private Long applicationId;
    private Long userId;
    private Integer roundNo;
    private LocalDateTime interviewTime;
    private String format;
    private String notes;
    private String result;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 聚合展示字段
    private String company;
    private String jobTitle;
    private String stage;
    private String jobId;
}
