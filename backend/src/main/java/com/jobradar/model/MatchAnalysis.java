package com.jobradar.model;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MatchAnalysis {
    private Long id;
    private Long userId;
    private Long jobId;
    private Long resumeId;
    private String status;
    private BigDecimal totalScore;
    private String dimensionJson;
    private String promptVersion;
    private String jdHash;
    private String resumeHash;
    private String model;
    private String engine;
    private String errorMsg;
    private LocalDateTime createdAt;
    private LocalDateTime finishedAt;

    // 聚合字段
    private String company;
    private String jobTitle;
    private String resumeTitle;
}
