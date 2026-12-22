package com.jobradar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.mapper.JobMapper;
import com.jobradar.mapper.JobRequirementMapper;
import com.jobradar.mapper.MatchMapper;
import com.jobradar.mapper.ResumeMapper;
import com.jobradar.model.Job;
import com.jobradar.model.JobRequirement;
import com.jobradar.model.MatchAnalysis;
import com.jobradar.model.MatchItem;
import com.jobradar.model.Resume;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 匹配分析执行器：AI 抽取证据 → 后端校验证据与计分 → 落库。
 * 关键点：总分永远由后端按规则计算，LLM 只提供每条要求的判定与证据引用。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AnalysisWorker {
    private final MatchMapper matchMapper;
    private final JobMapper jobMapper;
    private final ResumeMapper resumeMapper;
    private final JobRequirementMapper requirementMapper;
    private final AiService aiService;
    private final RuleEngine ruleEngine;
    private final ObjectMapper objectMapper;

    @Value("${ai.prompt-version:v1}")
    private String promptVersion;

    @Async("aiExecutor")
    public void runAsync(Long analysisId) {
        executeNow(analysisId, false);
    }

    public void executeNow(Long analysisId, boolean forceRule) {
        MatchAnalysis analysis = matchMapper.findById(analysisId);
        if (analysis == null) return;
        try {
            Job job = jobMapper.findById(analysis.getJobId());
            Resume resume = resumeMapper.findById(analysis.getResumeId());
            List<JobRequirement> reqs = requirementMapper.listByJob(analysis.getJobId());
            if (job == null || resume == null || reqs.isEmpty()) {
                throw new RuntimeException("岗位、简历或岗位要求不存在");
            }
            List<MatchItem> items = null;
            String engine = "RULE";
            String modelName = "rule-engine";
            String note = "";

            if (!forceRule && aiService.isAvailable()) {
                try {
                    Map<String, Object> aiResult = aiService.match(analysis.getUserId(), resume, reqs);
                    items = parseAiItems(aiResult, reqs, resume);
                    engine = "AI";
                    modelName = aiService.model();
                } catch (Exception e) {
                    note = "AI 调用失败，已降级为规则匹配：" + limit(rootMessage(e), 160);
                    log.warn("AI match failed, fallback to rule engine. analysisId={}, reason={}", analysisId, rootMessage(e));
                }
            }
            if (items == null) {
                items = ruleEngine.matchItems(resume, reqs);
            }

            // 归一化、证据回验、补全快照
            Map<Long, MatchItem> byReq = new HashMap<>();
            for (MatchItem it : items) {
                if (it.getRequirementId() != null) byReq.put(it.getRequirementId(), it);
            }
            Map<Long, MatchItem> ruleFallback = null;
            List<MatchItem> finalItems = new ArrayList<>();
            int unverified = 0;
            for (JobRequirement req : reqs) {
                MatchItem it = byReq.get(req.getId());
                if (it == null) {
                    if (ruleFallback == null) {
                        ruleFallback = new HashMap<>();
                        for (MatchItem r : ruleEngine.matchItems(resume, reqs)) ruleFallback.put(r.getRequirementId(), r);
                    }
                    it = ruleFallback.get(req.getId());
                }
                if (it == null) it = new MatchItem();
                it.setAnalysisId(analysisId);
                it.setRequirementId(req.getId());
                it.setReqType(req.getReqType());
                it.setReqContent(req.getContent());
                it.setReqCategory(req.getCategory());
                it.setWeight(req.getWeight() == null ? BigDecimal.valueOf("MUST".equals(req.getReqType()) ? 3.0 : 1.5) : req.getWeight());

                String level = it.getMatchLevel() == null ? "GAP" : it.getMatchLevel().toUpperCase(Locale.ROOT);
                if (!level.equals("MATCH") && !level.equals("PARTIAL") && !level.equals("GAP")) level = "GAP";
                String quote = it.getEvidenceQuote() == null ? "" : it.getEvidenceQuote().trim();
                if (quote.length() > 500) quote = quote.substring(0, 500);

                boolean verified = false;
                if (!"GAP".equals(level) && quote.length() >= 4) {
                    verified = verifyEvidence(resume.getRawText(), quote);
                }
                if (!verified && !"GAP".equals(level)) {
                    level = "MATCH".equals(level) ? "PARTIAL" : "GAP";
                    quote = "";
                }
                if ("GAP".equals(level)) quote = "";
                if (!verified) unverified++;

                it.setMatchLevel(level);
                it.setEvidenceQuote(quote);
                it.setEvidenceVerified(verified ? 1 : 0);
                String advice = it.getGapAdvice() == null ? "" : it.getGapAdvice().trim();
                if (advice.length() > 260) advice = advice.substring(0, 260);
                if ("MATCH".equals(level)) advice = "";
                if (advice.isBlank() && !"MATCH".equals(level)) {
                    advice = "PARTIAL".equals(level)
                            ? "有相关经历但证据不够直接，建议补充更具体、可量化的描述。"
                            : "简历暂未体现该项要求，建议补充对应项目、课程实践或技能说明。";
                }
                it.setGapAdvice(advice);
                finalItems.add(it);
            }

            // 后端确定性计分：硬性 70% + 加分 30%
            double mustW = 0, mustGot = 0, niceW = 0, niceGot = 0;
            int gapCount = 0, mustMatched = 0, mustTotal = 0, niceTotal = 0;
            for (MatchItem it : finalItems) {
                double w = it.getWeight() == null ? 1.0 : Math.max(0.1, it.getWeight().doubleValue());
                double v = switch (it.getMatchLevel()) {
                    case "MATCH" -> 1.0;
                    case "PARTIAL" -> 0.5;
                    default -> 0.0;
                };
                if ("GAP".equals(it.getMatchLevel())) gapCount++;
                if ("MUST".equals(it.getReqType())) {
                    mustW += w; mustGot += w * v; mustTotal++;
                    if ("MATCH".equals(it.getMatchLevel())) mustMatched++;
                } else {
                    niceW += w; niceGot += w * v; niceTotal++;
                }
            }
            Double mustScore = mustW > 0 ? round1(mustGot / mustW * 100.0) : null;
            Double niceScore = niceW > 0 ? round1(niceGot / niceW * 100.0) : null;
            double totalRaw;
            if (mustScore != null && niceScore != null) totalRaw = mustScore * 0.7 + niceScore * 0.3;
            else if (mustScore != null) totalRaw = mustScore;
            else if (niceScore != null) totalRaw = niceScore;
            else totalRaw = 0;
            BigDecimal totalScore = BigDecimal.valueOf(round1(totalRaw));

            Map<String, Object> dim = new LinkedHashMap<>();
            dim.put("mustScore", mustScore);
            dim.put("niceScore", niceScore);
            dim.put("mustWeight", round1(mustW));
            dim.put("niceWeight", round1(niceW));
            dim.put("gapCount", gapCount);
            dim.put("mustTotal", mustTotal);
            dim.put("mustMatched", mustMatched);
            dim.put("niceTotal", niceTotal);
            dim.put("unverifiedCount", unverified);
            dim.put("ruleVersion", "scoring-v2");

            matchMapper.deleteItems(analysisId);
            if (!finalItems.isEmpty()) matchMapper.insertItems(finalItems);
            matchMapper.updateResult(analysisId, "SUCCESS", totalScore,
                    objectMapper.writeValueAsString(dim), engine, modelName, note, LocalDateTime.now());
            log.info("Analysis done. id={}, engine={}, score={}, gaps={}", analysisId, engine, totalScore, gapCount);
        } catch (Exception e) {
            log.error("Analysis failed. id={}", analysisId, e);
            try {
                matchMapper.updateResult(analysisId, "FAILED", null, null, "RULE", "rule-engine",
                        "分析失败：" + limit(rootMessage(e), 250), LocalDateTime.now());
            } catch (Exception ignored) {
            }
        }
    }

    @SuppressWarnings("unchecked")
    private List<MatchItem> parseAiItems(Map<String, Object> aiResult, List<JobRequirement> reqs, Resume resume) {
        Object raw = aiResult.get("items");
        if (!(raw instanceof List<?> list) || list.isEmpty()) {
            throw new RuntimeException("AI 未返回有效的匹配明细");
        }
        Map<Long, JobRequirement> reqMap = new HashMap<>();
        for (JobRequirement r : reqs) reqMap.put(r.getId(), r);
        List<MatchItem> items = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m)) continue;
            Long reqId = asLong(m.get("requirementId"));
            if (reqId == null || !reqMap.containsKey(reqId)) continue;
            MatchItem it = new MatchItem();
            it.setRequirementId(reqId);
            it.setMatchLevel(str(m.get("matchLevel")).toUpperCase(Locale.ROOT));
            it.setEvidenceQuote(str(m.get("evidenceQuote")));
            it.setGapAdvice(str(m.get("gapAdvice")));
            items.add(it);
        }
        if (items.isEmpty()) throw new RuntimeException("AI 返回的 requirementId 均无法对应岗位要求");
        return items;
    }

    private Long asLong(Object o) {
        if (o == null) return null;
        try {
            if (o instanceof Number n) return n.longValue();
            return Long.parseLong(String.valueOf(o).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    /** 证据句必须能在简历原文中定位（忽略空白与大小写），防止模型编造证据 */
    private boolean verifyEvidence(String rawText, String quote) {
        if (rawText == null || quote == null) return false;
        String r = normalize(rawText);
        String q = normalize(quote);
        if (q.length() < 4) return false;
        return r.contains(q);
    }

    private String normalize(String s) {
        return s.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
    }

    private double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    private String rootMessage(Throwable e) {
        Throwable t = e;
        while (t.getCause() != null && t.getCause() != t) t = t.getCause();
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }

    private String limit(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }
}
