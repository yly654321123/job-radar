package com.jobradar.service;

import com.fasterxml.jackson.core.type.TypeReference;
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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AnalysisWorkerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("证据回验：原文可定位的保留 MATCH，编造的引用降级且不计分")
    void forgedEvidenceIsDowngradedAndNotScored() throws Exception {
        MatchMapper matchMapper = mock(MatchMapper.class);
        JobMapper jobMapper = mock(JobMapper.class);
        ResumeMapper resumeMapper = mock(ResumeMapper.class);
        JobRequirementMapper requirementMapper = mock(JobRequirementMapper.class);
        AiService aiService = mock(AiService.class);
        RuleEngine ruleEngine = mock(RuleEngine.class);
        AnalysisWorker worker = new AnalysisWorker(matchMapper, jobMapper, resumeMapper,
                requirementMapper, aiService, ruleEngine, objectMapper);

        MatchAnalysis analysis = new MatchAnalysis();
        analysis.setId(100L);
        analysis.setUserId(1L);
        analysis.setJobId(2L);
        analysis.setResumeId(3L);
        analysis.setStatus("PROCESSING");

        Job job = new Job();
        job.setId(2L);
        job.setUserId(1L);
        job.setCompany("测试公司");
        job.setJobTitle("后端开发工程师");

        Resume resume = new Resume();
        resume.setId(3L);
        resume.setUserId(1L);
        resume.setRawText("项目经历：使用 Java 开发订单系统，负责 MySQL 表设计与查询优化。");

        JobRequirement javaReq = requirement(11L, "MUST", "扎实的 Java 基础", 3.0);
        JobRequirement redisReq = requirement(12L, "NICE", "了解 Redis 缓存", 1.5);

        when(matchMapper.findById(100L)).thenReturn(analysis);
        when(jobMapper.findById(2L)).thenReturn(job);
        when(resumeMapper.findById(3L)).thenReturn(resume);
        when(requirementMapper.listByJob(2L)).thenReturn(List.of(javaReq, redisReq));
        when(ruleEngine.matchItems(eq(resume), anyList())).thenReturn(List.of(
                item(11L, "MATCH", "使用 Java 开发订单系统"),
                item(12L, "MATCH", "精通 Redis 集群运维与持久化") // 简历原文中不存在
        ));

        worker.executeNow(100L, true);

        ArgumentCaptor<List<MatchItem>> itemsCap = ArgumentCaptor.forClass(List.class);
        verify(matchMapper).deleteItems(100L);
        verify(matchMapper).insertItems(itemsCap.capture());
        List<MatchItem> saved = itemsCap.getValue();
        assertEquals(2, saved.size());

        MatchItem first = saved.get(0);
        assertEquals(11L, first.getRequirementId());
        assertEquals("MATCH", first.getMatchLevel());
        assertEquals(1, first.getEvidenceVerified());
        assertEquals("使用 Java 开发订单系统", first.getEvidenceQuote());
        assertEquals("", first.getGapAdvice());

        MatchItem second = saved.get(1);
        assertEquals(12L, second.getRequirementId());
        assertEquals("PARTIAL", second.getMatchLevel());
        assertEquals(0, second.getEvidenceVerified());
        assertEquals("", second.getEvidenceQuote());
        assertFalse(second.getGapAdvice().isBlank());

        ArgumentCaptor<BigDecimal> scoreCap = ArgumentCaptor.forClass(BigDecimal.class);
        ArgumentCaptor<String> dimCap = ArgumentCaptor.forClass(String.class);
        verify(matchMapper).updateResult(eq(100L), eq("SUCCESS"), scoreCap.capture(), dimCap.capture(),
                eq("RULE"), eq("rule-engine"), eq(""), any(LocalDateTime.class));

        // 硬性 100 分 * 0.7 + 加分 50 分 * 0.3 = 85.0
        assertEquals(0, new BigDecimal("85.0").compareTo(scoreCap.getValue()));

        Map<String, Object> dim = objectMapper.readValue(dimCap.getValue(), new TypeReference<>() {});
        assertEquals(100.0, ((Number) dim.get("mustScore")).doubleValue());
        assertEquals(50.0, ((Number) dim.get("niceScore")).doubleValue());
        assertEquals(0, ((Number) dim.get("gapCount")).intValue());
        assertEquals(1, ((Number) dim.get("unverifiedCount")).intValue());
        assertEquals(1, ((Number) dim.get("mustMatched")).intValue());
        assertEquals(2, ((Number) dim.get("mustTotal")).intValue() + ((Number) dim.get("niceTotal")).intValue());
    }

    private JobRequirement requirement(long id, String reqType, String content, double weight) {
        JobRequirement r = new JobRequirement();
        r.setId(id);
        r.setJobId(2L);
        r.setReqType(reqType);
        r.setCategory("SKILL");
        r.setContent(content);
        r.setWeight(BigDecimal.valueOf(weight));
        return r;
    }

    private MatchItem item(long reqId, String level, String quote) {
        MatchItem it = new MatchItem();
        it.setRequirementId(reqId);
        it.setMatchLevel(level);
        it.setEvidenceQuote(quote);
        it.setGapAdvice(level.equals("MATCH") ? "" : "旧建议");
        return it;
    }
}
