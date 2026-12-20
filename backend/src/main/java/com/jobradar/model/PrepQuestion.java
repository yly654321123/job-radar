package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class PrepQuestion {
    private Long id;
    private Long analysisId;
    private Long jobId;
    private Long userId;
    private String type;
    private String question;
    private String answerOutline;
    private String source;
    private String masteryStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
