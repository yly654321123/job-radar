package com.jobradar.controller;

import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.dto.Requests;
import com.jobradar.service.ResumeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/resumes")
@RequiredArgsConstructor
public class ResumeController {
    private final ResumeService resumeService;

    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(resumeService.list(UserContext.userId()));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(resumeService.detail(UserContext.userId(), id));
    }

    @PostMapping("/text")
    public Result<Map<String, Object>> createFromText(@Valid @RequestBody Requests.ResumeText req) {
        return Result.ok(resumeService.createFromText(UserContext.userId(), req));
    }

    @PostMapping("/upload")
    public Result<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "title", required = false) String title) {
        return Result.ok(resumeService.upload(UserContext.userId(), file, title));
    }

    @PostMapping("/{id}/versions")
    public Result<Map<String, Object>> newVersion(@PathVariable Long id, @RequestBody Requests.ResumeVersion req) {
        return Result.ok(resumeService.saveAsNewVersion(UserContext.userId(), id, req));
    }

    @PatchMapping("/{id}/default")
    public Result<Void> setDefault(@PathVariable Long id) {
        resumeService.setDefault(UserContext.userId(), id);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        resumeService.delete(UserContext.userId(), id);
        return Result.ok();
    }
}
