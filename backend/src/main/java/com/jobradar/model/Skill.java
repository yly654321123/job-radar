package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Skill {
    private Long id;
    private String name;
    private String aliases;
    private String category;
    private LocalDateTime createdAt;
}
