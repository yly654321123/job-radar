package com.jobradar.service;

import com.jobradar.mapper.SkillMapper;
import com.jobradar.model.JobRequirement;
import com.jobradar.model.MatchItem;
import com.jobradar.model.Resume;
import com.jobradar.model.Skill;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RuleEngineTest {

    private Skill java;
    private Skill mysql;
    private Skill redis;

    @BeforeEach
    void setUp() {
        java = skill(1L, "Java", "Java,JavaSE");
        mysql = skill(2L, "MySQL", "MySQL");
        redis = skill(3L, "Redis", "Redis");
    }

    @Test
    @DisplayName("技能类要求：简历出现关键词则 MATCH 并给出原文证据，否则 GAP")
    void matchSkillRequirements() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        Resume r = new Resume();
        r.setRawText("掌握 Java 与 MySQL，参与过订单系统的开发与查询优化。");

        JobRequirement javaReq = req(1L, "MUST", "SKILL", "熟练掌握 Java", 3.0);
        javaReq.setSkillId(1L);
        JobRequirement redisReq = req(2L, "NICE", "SKILL", "熟悉 Redis 缓存", 1.5);
        redisReq.setSkillId(3L);

        List<MatchItem> items = engine.matchItems(r, List.of(javaReq, redisReq));

        assertEquals(2, items.size());
        MatchItem hit = items.get(0);
        assertEquals("MATCH", hit.getMatchLevel());
        assertEquals(1, hit.getEvidenceVerified());
        assertTrue(hit.getEvidenceQuote().contains("Java"));
        assertTrue(r.getRawText().contains(hit.getEvidenceQuote()));
        assertEquals("", hit.getGapAdvice());

        MatchItem miss = items.get(1);
        assertEquals("GAP", miss.getMatchLevel());
        assertEquals(0, miss.getEvidenceVerified());
        assertEquals("", miss.getEvidenceQuote());
        assertTrue(miss.getGapAdvice().contains("Redis"));
    }

    @Test
    @DisplayName("非技能类要求：经历类要求有实践证据时给 PARTIAL 并提示补充量化成果")
    void matchExperienceRequirement() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        Resume r = new Resume();
        r.setRawText("项目经历：负责校园二手交易平台的订单模块开发。");

        JobRequirement expReq = req(3L, "MUST", "EXPERIENCE", "有实际项目开发经验", 3.0);
        List<MatchItem> items = engine.matchItems(r, List.of(expReq));

        MatchItem it = items.get(0);
        assertEquals("PARTIAL", it.getMatchLevel());
        assertEquals(1, it.getEvidenceVerified());
        assertTrue(it.getEvidenceQuote().contains("项目"));
        assertFalse(it.getGapAdvice().isBlank());
    }

    @Test
    @DisplayName("简历解析：按段落拆分教育/项目并抽取命中的技能")
    void parseResumeSectionsAndSkills() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        String raw = "教育背景\n2022-2026 某某大学 计算机科学与技术 本科\n"
                + "项目经历\n校园二手交易平台：使用 Java 与 MySQL 实现订单与搜索模块。\n"
                + "技能\n熟悉 Redis 缓存。";
        Map<String, Object> parsed = engine.parseResume(raw);

        assertTrue(String.valueOf(parsed.get("education")).contains("某某大学"));
        assertTrue(String.valueOf(parsed.get("projects")).contains("二手交易平台"));
        List<?> skills = (List<?>) parsed.get("skills");
        assertEquals(3, skills.size());
        String joined = skills.toString();
        assertTrue(joined.contains("Java") && joined.contains("MySQL") && joined.contains("Redis"));
    }

    @Test
    @DisplayName("JD 解析：识别硬性技能要求、加分项与学历要求")
    void parseJobSplitsMustAndNiceRequirements() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        String jd = "岗位职责：\n1. 负责后端服务的设计与开发\n"
                + "任职要求：\n1. 熟练掌握 Java 与 MySQL\n2. 熟悉 Redis 缓存的使用\n"
                + "3. 有开源项目贡献者优先\n4. 本科及以上学历";
        Map<String, Object> parsed = engine.parseJob(jd);

        List<Map<String, Object>> reqs = (List<Map<String, Object>>) parsed.get("requirements");
        assertNotNull(reqs);
        assertFalse(reqs.isEmpty());

        boolean hasJavaMust = reqs.stream().anyMatch(m -> "MUST".equals(m.get("reqType"))
                && "Java".equals(m.get("skill")));
        boolean hasRedisMust = reqs.stream().anyMatch(m -> "MUST".equals(m.get("reqType"))
                && "Redis".equals(m.get("skill")));
        boolean hasNice = reqs.stream().anyMatch(m -> "NICE".equals(m.get("reqType"))
                && String.valueOf(m.get("content")).contains("优先"));
        boolean hasEducation = reqs.stream().anyMatch(m -> "EDUCATION".equals(m.get("category")));

        assertTrue(hasJavaMust);
        assertTrue(hasRedisMust);
        assertTrue(hasNice);
        assertTrue(hasEducation);
    }

    private Skill skill(long id, String name, String aliases) {
        Skill s = new Skill();
        s.setId(id);
        s.setName(name);
        s.setAliases(aliases);
        s.setCategory("BACKEND");
        return s;
    }

    private JobRequirement req(long id, String reqType, String category, String content, double weight) {
        JobRequirement r = new JobRequirement();
        r.setId(id);
        r.setJobId(1L);
        r.setReqType(reqType);
        r.setCategory(category);
        r.setContent(content);
        r.setWeight(BigDecimal.valueOf(weight));
        return r;
    }
}
