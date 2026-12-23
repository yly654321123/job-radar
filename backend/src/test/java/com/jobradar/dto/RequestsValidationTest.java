package com.jobradar.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequestsValidationTest {
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void rejectsOverlongJobFields() {
        String longName = "A".repeat(5000);
        Requests.JobCreate req = new Requests.JobCreate(longName, "测试岗", "北京", null, null, "",
                "熟悉 Java 和 MySQL，负责后端接口开发与性能优化。");
        Set<ConstraintViolation<Requests.JobCreate>> errors = validator.validate(req);
        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(e -> e.getPropertyPath().toString().equals("company")));
    }

    @Test
    void rejectsOverlongProfileFields() {
        Requests.Profile req = new Requests.Profile("B".repeat(200), null, null, null, null, null);
        Set<ConstraintViolation<Requests.Profile>> errors = validator.validate(req);
        assertFalse(errors.isEmpty());
    }

    @Test
    void rejectsNegativeInterviewRound() {
        Requests.InterviewInput req = new Requests.InterviewInput(-1, LocalDateTime.now(), "视频面试", "", "PENDING");
        Set<ConstraintViolation<Requests.InterviewInput>> errors = validator.validate(req);
        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().anyMatch(e -> e.getPropertyPath().toString().equals("roundNo")));
    }

    @Test
    void acceptsNormalRequests() {
        Requests.JobCreate req = new Requests.JobCreate("某科技有限公司", "Java 后端开发", "北京", 8000, 15000, "",
                "熟悉 Java 和 MySQL，负责后端接口开发与性能优化。");
        assertTrue(validator.validate(req).isEmpty());
        Requests.InterviewInput it = new Requests.InterviewInput(1, LocalDateTime.now(), "视频面试", "", "PENDING");
        assertTrue(validator.validate(it).isEmpty());
    }
}
