package com.jobradar.model;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class User {
    private Long id;
    private String username;
    private String passwordHash;
    private String nickname;
    private String email;
    private String role;
    private String targetRole;
    private String targetCity;
    private Integer expectedSalaryMin;
    private Integer expectedSalaryMax;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
