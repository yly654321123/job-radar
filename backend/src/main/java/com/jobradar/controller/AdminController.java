package com.jobradar.controller;

import com.jobradar.common.BizException;
import com.jobradar.common.Result;
import com.jobradar.common.UserContext;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.AiLogMapper;
import com.jobradar.mapper.SkillMapper;
import com.jobradar.model.AiCallLog;
import com.jobradar.model.Skill;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {
    private final SkillMapper skillMapper;
    private final AiLogMapper aiLogMapper;

    private void requireAdmin() {
        if (!"ADMIN".equals(UserContext.role())) throw new BizException(403, "需要管理员权限");
    }

    @GetMapping("/skills")
    public Result<List<Skill>> skills(@RequestParam(required = false) String q) {
        requireAdmin();
        return Result.ok(skillMapper.search(com.jobradar.common.SqlLike.escape(q)));
    }

    @PostMapping("/skills")
    public Result<Skill> addSkill(@Valid @RequestBody Requests.SkillInput req) {
        requireAdmin();
        String name = req.name().trim();
        if (name.length() > 60) throw new BizException("技能名称过长");
        Skill s = new Skill();
        s.setName(name);
        s.setAliases(req.aliases() == null ? "" : req.aliases().trim());
        s.setCategory(req.category() == null || req.category().isBlank() ? "通用" : req.category().trim());
        skillMapper.insert(s);
        return Result.ok(skillMapper.findById(s.getId()));
    }

    @PutMapping("/skills/{id}")
    public Result<Skill> updateSkill(@PathVariable Long id, @Valid @RequestBody Requests.SkillInput req) {
        requireAdmin();
        Skill s = skillMapper.findById(id);
        if (s == null) throw new BizException(404, "技能不存在");
        s.setName(req.name().trim());
        s.setAliases(req.aliases() == null ? "" : req.aliases().trim());
        s.setCategory(req.category() == null || req.category().isBlank() ? "通用" : req.category().trim());
        skillMapper.update(s);
        return Result.ok(skillMapper.findById(id));
    }

    @DeleteMapping("/skills/{id}")
    public Result<Void> deleteSkill(@PathVariable Long id) {
        requireAdmin();
        skillMapper.delete(id);
        return Result.ok();
    }

    @GetMapping("/ai-logs")
    public Result<List<AiCallLog>> aiLogs(@RequestParam(defaultValue = "50") int limit) {
        requireAdmin();
        int n = Math.max(1, Math.min(limit, 200));
        return Result.ok(aiLogMapper.list(n));
    }
}
