package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ResumeSkill {
    private Long id;
    private Long resumeId;
    private Long skillId;
    private String rawName;
    private String evidenceText;
    private String source;
    private LocalDateTime createdAt;
    private String skillName;
}
