package com.jobradar.model;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Application {
    private Long id;
    private Long userId;
    private Long jobId;
    private Long resumeId;
    private String stage;
    private LocalDateTime nextActionAt;
    private String nextActionNote;
    private String closedReason;
    private LocalDateTime appliedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 聚合展示字段
    private String company;
    private String jobTitle;
    private String city;
    private Integer salaryMin;
    private Integer salaryMax;
    private BigDecimal score;
    private String engine;
    private String resumeTitle;
    private Integer interviewCount;
}
