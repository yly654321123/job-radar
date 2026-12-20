package com.jobradar.controller;

import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.dto.Requests;
import com.jobradar.model.Job;
import com.jobradar.model.PrepQuestion;
import com.jobradar.service.JobService;
import com.jobradar.service.MatchService;
import com.jobradar.service.QuestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {
    private final JobService jobService;
    private final MatchService matchService;
    private final QuestionService questionService;

    @GetMapping
    public Result<List<Job>> list(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) String stage) {
        return Result.ok(jobService.list(UserContext.userId(), q, stage));
    }

    @PostMapping
    public Result<Map<String, Object>> create(@Valid @RequestBody Requests.JobCreate req) {
        return Result.ok(jobService.create(UserContext.userId(), req));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(jobService.detail(UserContext.userId(), id));
    }

    @PutMapping("/{id}")
    public Result<Map<String, Object>> update(@PathVariable Long id, @RequestBody Requests.JobUpdate req) {
        return Result.ok(jobService.update(UserContext.userId(), id, req));
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        jobService.delete(UserContext.userId(), id);
        return Result.ok();
    }

    @PostMapping("/{id}/parse")
    public Result<Map<String, Object>> reparse(@PathVariable Long id) {
        return Result.ok(jobService.reparse(UserContext.userId(), id));
    }

    @PutMapping("/{id}/requirements")
    public Result<Map<String, Object>> saveRequirements(@PathVariable Long id, @RequestBody Requests.RequirementsSave req) {
        return Result.ok(jobService.saveRequirements(UserContext.userId(), id, req));
    }

    @PostMapping("/{id}/analyze")
    public Result<Map<String, Object>> analyze(@PathVariable Long id,
                                               @RequestBody(required = false) Requests.AnalyzeRequest req) {
        Long resumeId = req == null ? null : req.resumeId();
        return Result.ok(matchService.start(UserContext.userId(), id, resumeId));
    }

    @GetMapping("/{id}/questions")
    public Result<List<PrepQuestion>> questions(@PathVariable Long id) {
        return Result.ok(questionService.list(UserContext.userId(), id));
    }

    @PostMapping("/{id}/questions/generate")
    public Result<List<PrepQuestion>> generateQuestions(@PathVariable Long id) {
        return Result.ok(questionService.generate(UserContext.userId(), id));
    }
}
