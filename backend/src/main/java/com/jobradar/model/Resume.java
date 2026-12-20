package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Resume {
    private Long id;
    private Long userId;
    private String title;
    private Integer versionNo;
    private Integer isDefault;
    private String originalFileName;
    private String filePath;
    private String rawText;
    private String parsedJson;
    private String contentHash;
    private String parseStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
