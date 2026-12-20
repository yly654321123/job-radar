package com.jobradar.controller;

import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.dto.Requests;
import com.jobradar.model.Interview;
import com.jobradar.service.ApplicationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/interviews")
@RequiredArgsConstructor
public class InterviewController {
    private final ApplicationService applicationService;

    @GetMapping
    public Result<List<Interview>> list() {
        return Result.ok(applicationService.listInterviews(UserContext.userId()));
    }

    @PutMapping("/{id}")
    public Result<Interview> update(@PathVariable Long id, @Valid @RequestBody Requests.InterviewInput req) {
        return Result.ok(applicationService.updateInterview(UserContext.userId(), id, req));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        applicationService.deleteInterview(UserContext.userId(), id);
        return Result.ok();
    }
}
