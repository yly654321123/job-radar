package com.jobradar.controller;

import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.dto.Requests;
import com.jobradar.model.Application;
import com.jobradar.model.Interview;
import com.jobradar.service.ApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationController {
    private final ApplicationService applicationService;

    @GetMapping
    public Result<List<Application>> kanban() {
        return Result.ok(applicationService.kanban(UserContext.userId()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(applicationService.detail(UserContext.userId(), id));
    }

    @PatchMapping("/{id}/stage")
    public Result<Map<String, Object>> stage(@PathVariable Long id, @Valid @RequestBody Requests.StageChange req) {
        return Result.ok(applicationService.changeStage(UserContext.userId(), id, req));
    }

    @PatchMapping("/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id, @RequestBody Requests.ApplicationUpdate req) {
        return Result.ok(applicationService.update(UserContext.userId(), id, req));
    }

    @PostMapping("/{id}/interviews")
    public Result<Map<String, Object>> addInterview(@PathVariable Long id, @Valid @RequestBody Requests.InterviewInput req) {
        return Result.ok(applicationService.addInterview(UserContext.userId(), id, req));
    }
}
