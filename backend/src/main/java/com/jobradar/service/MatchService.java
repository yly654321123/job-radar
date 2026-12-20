package com.jobradar.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.common.BizException;
import com.jobradar.mapper.JobRequirementMapper;
import com.jobradar.mapper.MatchMapper;
import com.jobradar.model.Job;
import com.jobradar.model.JobRequirement;
import com.jobradar.model.MatchAnalysis;
import com.jobradar.model.Resume;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class MatchService {
    private final MatchMapper matchMapper;
    private final JobRequirementMapper requirementMapper;
    private final JobService jobService;
    private final ResumeService resumeService;
    private final AnalysisWorker analysisWorker;
    private final AiService aiService;
    private final ObjectMapper objectMapper;

    @Value("${ai.prompt-version:v1}")
    private String promptVersion;

    public Map<String, Object> start(Long userId, Long jobId, Long resumeId) {
        Job job = jobService.mustOwn(userId, jobId);
        Resume resume = (resumeId == null) ? resumeService.getDefaultOrThrow(userId) : resumeService.mustOwn(userId, resumeId);
        List<JobRequirement> reqs = requirementMapper.listByJob(jobId);
        if (reqs.isEmpty()) throw new BizException("该岗位还没有解析出要求，请先重新解析 JD");

        MatchAnalysis cached = matchMapper.findCache(jobId, resume.getId(), job.getJdHash(), resume.getContentHash(), promptVersion);
        if (cached != null) return startResult(cached, true);

        MatchAnalysis processing = matchMapper.findProcessing(jobId, resume.getId());
        if (processing != null) return startResult(processing, false);

        MatchAnalysis a = new MatchAnalysis();
        a.setUserId(userId);
        a.setJobId(jobId);
        a.setResumeId(resume.getId());
        a.setStatus("PROCESSING");
        a.setPromptVersion(promptVersion);
        a.setJdHash(job.getJdHash());
        a.setResumeHash(resume.getContentHash());
        boolean ai = aiService.isAvailable();
        a.setModel(ai ? aiService.model() : "rule-engine");
        a.setEngine(ai ? "AI" : "RULE");
        matchMapper.insertAnalysis(a);

        analysisWorker.runAsync(a.getId());
        return startResult(matchMapper.findById(a.getId()), false);
    }

    private Map<String, Object> startResult(MatchAnalysis a, boolean cached) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("analysisId", a.getId());
        out.put("status", a.getStatus());
        out.put("cached", cached);
        return out;
    }

    public Map<String, Object> get(Long userId, Long analysisId) {
        MatchAnalysis a = matchMapper.findDetailById(analysisId);
        if (a == null || !a.getUserId().equals(userId)) throw new BizException(404, "分析记录不存在或无权访问");
        Map<String, Object> m = objectMapper.convertValue(a, new TypeReference<LinkedHashMap<String, Object>>() {});
        m.remove("dimensionJson");
        m.put("dimension", parseDimension(a.getDimensionJson()));
        m.put("items", "SUCCESS".equals(a.getStatus()) ? matchMapper.listItems(analysisId) : List.of());
        return m;
    }

    public void updateItemResume(Long userId, Long jobId, Long resumeId) {
        // 预留：由 ApplicationService 维护投递所用简历
    }

    private Map<String, Object> parseDimension(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (Exception e) {
            return null;
        }
    }
}
