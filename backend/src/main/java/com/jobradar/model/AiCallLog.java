package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AiCallLog {
    private Long id;
    private Long userId;
    private String scene;
    private String model;
    private Integer promptTokens;
    private Integer completionTokens;
    private Integer latencyMs;
    private Integer success;
    private String errorCode;
    private LocalDateTime createdAt;
}
