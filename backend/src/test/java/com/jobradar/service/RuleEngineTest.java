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

    @Test
    @DisplayName("学历要求按层次比较：硕士门槛对本科简历判 GAP，大专门槛判 MATCH")
    void educationRequirementComparesDegreeLevel() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        Resume r = new Resume();
        r.setRawText("教育背景\n2024.09 - 2028.06  信阳学院  计算机科学与技术  本科");

        JobRequirement master = req(10L, "MUST", "EDUCATION", "硕士及以上学历", 3.0);
        JobRequirement bachelor = req(11L, "MUST", "EDUCATION", "本科及以上学历", 3.0);
        JobRequirement college = req(12L, "MUST", "EDUCATION", "大专及以上学历，计算机相关专业", 3.0);
        List<MatchItem> items = engine.matchItems(r, List.of(master, bachelor, college));

        assertEquals("GAP", items.get(0).getMatchLevel());
        assertEquals(0, items.get(0).getEvidenceVerified());
        assertTrue(items.get(0).getGapAdvice().contains("硕士"));
        assertEquals("MATCH", items.get(1).getMatchLevel());
        assertTrue(items.get(1).getEvidenceQuote().contains("本科"));
        assertEquals("MATCH", items.get(2).getMatchLevel());
    }

    @Test
    @DisplayName("单行 JD：按「1、」「2.」编号拆成多条要求，不再整段当成一条")
    void parseJobSplitsSingleLineNumbering() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        String jd = "岗位职责1、负责后端接口开发与联调2、参与数据库设计与优化"
                + "任职要求1、本科及以上学历2、熟悉 Java 与 MySQL3、了解 Redis 者优先";
        Map<String, Object> parsed = engine.parseJob(jd);

        List<Map<String, Object>> reqs = (List<Map<String, Object>>) parsed.get("requirements");
        assertTrue(reqs.size() >= 5, "应拆出多条要求，实际 " + reqs.size());
        assertTrue(reqs.stream().anyMatch(m -> "MUST".equals(m.get("reqType")) && "Java".equals(m.get("skill"))));
        assertTrue(reqs.stream().anyMatch(m -> "MUST".equals(m.get("reqType")) && "MySQL".equals(m.get("skill"))));
        assertTrue(reqs.stream().anyMatch(m -> "NICE".equals(m.get("reqType")) && "Redis".equals(m.get("skill"))));
        assertTrue(reqs.stream().anyMatch(m -> "EDUCATION".equals(m.get("category"))
                && String.valueOf(m.get("content")).contains("本科")));
    }

    @Test
    @DisplayName("非技能要求：不把「姓名 | 求职意向」抬头行当成经历证据")
    void evidenceSkipsResumeHeaderLine() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        Resume r = new Resume();
        r.setRawText("小明同学 | Java 后端开发实习生\n求职意向：Java 后端开发实习生 / 杭州\n"
                + "项目经历：负责校园二手交易平台的订单模块开发。");
        JobRequirement other = req(13L, "MUST", "OTHER", "负责电气设备的现场调试与技术支持", 3.0);

        MatchItem it = engine.matchItems(r, List.of(other)).get(0);
        assertEquals("PARTIAL", it.getMatchLevel());
        assertFalse(it.getEvidenceQuote().contains("求职意向"));
        assertTrue(it.getEvidenceQuote().contains("订单模块"));
    }

    @Test
    @DisplayName("JD 解析：「专业基础扎实」这类兴趣描述不应被当成学历要求")
    void classifyDoesNotTreatMajorBasicsAsEducation() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        String jd = "任职要求：\n1. 本科及以上学历\n2. 对电气设计研发有浓厚的兴趣，专业基础知识全面扎实";
        List<Map<String, Object>> reqs = (List<Map<String, Object>>) engine.parseJob(jd).get("requirements");

        long education = reqs.stream().filter(m -> "EDUCATION".equals(m.get("category"))).count();
        assertEquals(1, education);
        assertTrue(reqs.stream().anyMatch(m -> "EDUCATION".equals(m.get("category"))
                && String.valueOf(m.get("content")).contains("本科")));
    }

    @Test
    @DisplayName("学历达标但专业不对口时降为 PARTIAL 并说明原因，专业不限或对口时保持 MATCH")
    void educationMajorMismatchDowngradesToPartial() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        Resume r = new Resume();
        r.setRawText("教育背景\n2024.09 - 2028.06  信阳学院  计算机科学与技术  本科");

        JobRequirement sameMajor = req(20L, "MUST", "EDUCATION", "本科及以上学历，计算机或相关专业", 3.0);
        JobRequirement otherMajor = req(21L, "MUST", "EDUCATION",
                "本科及以上学历，电气工程及其自动化、机电一体化等相关专业", 3.0);
        JobRequirement noMajorLimit = req(22L, "MUST", "EDUCATION", "本科及以上学历，专业不限", 3.0);
        List<MatchItem> items = engine.matchItems(r, List.of(sameMajor, otherMajor, noMajorLimit));

        assertEquals("MATCH", items.get(0).getMatchLevel());
        assertEquals("PARTIAL", items.get(1).getMatchLevel());
        assertEquals(1, items.get(1).getEvidenceVerified());
        assertTrue(items.get(1).getGapAdvice().contains("电气"));
        assertTrue(items.get(1).getGapAdvice().contains("专业"));
        assertTrue(items.get(1).getEvidenceQuote().contains("计算机科学与技术"));
        assertEquals("MATCH", items.get(2).getMatchLevel());
    }

    @Test
    @DisplayName("技能证据：引用原文时跳过「姓名 | 求职意向」抬头行")
    void skillEvidenceSkipsResumeHeaderLine() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        Resume r = new Resume();
        r.setRawText("小明同学 | Java 后端开发实习生\n求职意向：Java 后端开发实习生 / 杭州\n"
                + "项目经历\n订单中心：使用 Java 与 MySQL 重构订单服务。");
        JobRequirement javaReq = req(23L, "MUST", "SKILL", "熟悉 Java 开发", 4.0);
        javaReq.setSkillId(1L);

        MatchItem it = engine.matchItems(r, List.of(javaReq)).get(0);
        assertEquals("MATCH", it.getMatchLevel());
        assertFalse(it.getEvidenceQuote().contains("小明同学"));
        assertFalse(it.getEvidenceQuote().contains("求职意向"));
        assertTrue(it.getEvidenceQuote().contains("订单中心"));
    }

    @Test
    @DisplayName("JD 解析：跳过【】栏目名、工作地点与投递邮箱等非能力要求行")
    void parseJobIgnoresSectionHeadersAndContactInfo() {
        SkillMapper skillMapper = mock(SkillMapper.class);
        when(skillMapper.listAll()).thenReturn(List.of(java, mysql, redis));
        RuleEngine engine = new RuleEngine(new SkillNormalizer(skillMapper));

        String jd = "【岗位职责】\n"
                + "1、负责企业信息化、数字化业务、制造MES等相关系统的全生命周期管理\n"
                + "2、跟踪信息化、数字化及MES系统领域的技术动态，主动学习新技术\n"
                + "【专业要求】\n向所有理工科专业开放\n"
                + "【工作地点】\n广东惠州\n"
                + "【投递路径1】邮箱：hr@example.com（请注明：学校+岗位+姓名）\n"
                + "【投递路径2】网申链接：https://example.com/recruitment";
        List<Map<String, Object>> reqs = (List<Map<String, Object>>) engine.parseJob(jd).get("requirements");

        String all = reqs.toString();
        assertFalse(all.contains("【岗位职责】"));
        assertFalse(all.contains("【工作地点】"));
        assertFalse(all.contains("广东惠州"));
        assertFalse(all.contains("hr@example.com"));
        assertFalse(all.contains("https://"));
        assertTrue(all.contains("理工科专业"));
        assertTrue(all.contains("MES"));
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
