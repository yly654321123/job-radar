package com.jobradar.model;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class JobRequirement {
    private Long id;
    private Long jobId;
    private String reqType;
    private String category;
    private Long skillId;
    private String content;
    private BigDecimal weight;
    private Integer sortNo;
    private String skillName;
}
