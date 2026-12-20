package com.jobradar.controller;

import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.dto.Requests;
import com.jobradar.service.QuestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/questions")
@RequiredArgsConstructor
public class QuestionController {
    private final QuestionService questionService;

    @PatchMapping("/{id}")
    public Result<Void> updateMastery(@PathVariable Long id, @Valid @RequestBody Requests.QuestionUpdate req) {
        questionService.updateMastery(UserContext.userId(), id, req.masteryStatus());
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        questionService.delete(UserContext.userId(), id);
        return Result.ok();
    }
}
