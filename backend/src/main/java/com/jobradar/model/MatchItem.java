package com.jobradar.model;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class MatchItem {
    private Long id;
    private Long analysisId;
    private Long requirementId;
    private String matchLevel;
    private String evidenceQuote;
    private Integer evidenceVerified;
    private String gapAdvice;
    private BigDecimal weight;
    private String reqType;
    private String reqContent;
    private String reqCategory;
    private String skillName;
}
