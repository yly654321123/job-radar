package com.jobradar.controller;

import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {
    private final DashboardService dashboardService;

    @GetMapping("/workbench")
    public Result<Map<String, Object>> workbench() {
        return Result.ok(dashboardService.workbench(UserContext.userId()));
    }

    @GetMapping("/insights")
    public Result<Map<String, Object>> insights() {
        return Result.ok(dashboardService.insights(UserContext.userId()));
    }
}
