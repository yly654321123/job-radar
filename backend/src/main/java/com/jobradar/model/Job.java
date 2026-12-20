package com.jobradar.model;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class Job {
    private Long id;
    private Long userId;
    private String company;
    private String jobTitle;
    private String city;
    private Integer salaryMin;
    private Integer salaryMax;
    private String sourceUrl;
    private String jdRaw;
    private String jdHash;
    private String parseStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 列表/详情用的聚合字段
    private Long applicationId;
    private String stage;
    private LocalDateTime nextActionAt;
    private String nextActionNote;
    private LocalDateTime appliedAt;
    private BigDecimal latestScore;
    private String latestEngine;
    private Long latestAnalysisId;
    private Integer analysisCount;
}
