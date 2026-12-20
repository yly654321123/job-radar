package com.jobradar.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.common.HashUtil;
import com.jobradar.mapper.*;
import com.jobradar.model.*;
import com.jobradar.service.AnalysisWorker;
import com.jobradar.service.RuleEngine;
import com.jobradar.service.SkillNormalizer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 首次启动时写入演示账号与示例数据（demo / demo123，admin / admin123）。
 * 仅当 demo 用户不存在时执行，且分析统一使用规则引擎，绝不消耗 AI 额度。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {
    private final UserMapper userMapper;
    private final ResumeMapper resumeMapper;
    private final ResumeSkillMapper resumeSkillMapper;
    private final SkillMapper skillMapper;
    private final JobMapper jobMapper;
    private final JobRequirementMapper requirementMapper;
    private final ApplicationMapper applicationMapper;
    private final InterviewMapper interviewMapper;
    private final MatchMapper matchMapper;
    private final PasswordEncoder passwordEncoder;
    private final SkillNormalizer skillNormalizer;
    private final RuleEngine ruleEngine;
    private final AnalysisWorker analysisWorker;
    private final ObjectMapper objectMapper;

    private record Ev(int day, int hour, int minute, String from, String to, String note) {}
    private record Mtg(int day, int hour, int minute, int round, String format, String result, String notes) {}

    @Override
    public void run(String... args) {
        try {
            if (userMapper.findByUsername("demo") != null) return;
            if (skillMapper.listAll().isEmpty()) {
                log.warn("skill 表为空，跳过演示数据初始化；请先执行 database/data.sql");
                return;
            }
            seed();
            log.info("演示数据初始化完成：demo / demo123，admin / admin123");
        } catch (Exception e) {
            log.error("Demo data init failed (app continues to run): {}", e.getMessage(), e);
        }
    }

    private void seed() throws Exception {
        User admin = new User();
        admin.setUsername("admin");
        admin.setPasswordHash(passwordEncoder.encode("admin123"));
        admin.setNickname("系统管理员");
        admin.setEmail("");
        admin.setRole("ADMIN");
        admin.setTargetRole("");
        admin.setTargetCity("");
        userMapper.insert(admin);

        User demo = new User();
        demo.setUsername("demo");
        demo.setPasswordHash(passwordEncoder.encode("demo123"));
        demo.setNickname("小明同学");
        demo.setEmail("demo@jobradar.local");
        demo.setRole("USER");
        demo.setTargetRole("Java 后端开发实习生");
        demo.setTargetCity("杭州");
        demo.setExpectedSalaryMin(5000);
        demo.setExpectedSalaryMax(9000);
        userMapper.insert(demo);
        Long uid = demo.getId();

        // ---------------- 简历 ----------------
        String raw = """
                小明同学 | Java 后端开发实习生
                求职意向：Java 后端开发实习生 / 杭州

                教育背景
                2024.09 - 2028.06  信阳学院  计算机科学与技术  本科
                主修课程：数据结构、操作系统、计算机网络、数据库原理；GPA 4.2/5.0，校级奖学金两次。

                实习经历
                2025.07 - 2025.09  云栖数据科技有限公司  Java 开发实习生
                - 参与订单中心重构，使用 Spring Boot + MyBatis 实现订单查询与导出接口，基于 Redis 缓存热点数据，接口平均响应从 420ms 降至 160ms。
                - 编写 MySQL 慢查询分析文档，为订单表增加联合索引，批量导出任务耗时缩短约 60%。

                项目经历
                2025.03 - 2025.06  校园二手交易平台（课程项目） 后端负责人
                - 技术栈：Spring Boot、Spring MVC、MyBatis、MySQL、Redis、JWT，前端使用 Vue 3 + Element Plus。
                - 负责商品发布、搜索、订单与收藏模块，设计 12 张数据表，使用 MyBatis 动态 SQL 完成多条件筛选。
                - 使用 JWT + 拦截器实现登录鉴权，统一返回体与全局异常处理，编写 40+ 条接口测试。
                2024.09 - 2025.01  实验室设备预约系统 独立开发
                - 使用 Spring Boot + MyBatis + MySQL 实现设备预约、冲突校验与审批流，使用 Redis 缓存设备列表。
                - 用 Docker Compose 编排 MySQL 与后端服务，编写部署文档，课程答辩获评优秀。

                专业技能
                - 熟悉 Java 基础与面向对象设计，了解 JVM 内存结构与垃圾回收机制。
                - 熟悉 Spring Boot、Spring MVC、MyBatis，能够独立完成 RESTful 接口开发。
                - 熟悉 MySQL 索引、事务与常用优化手段；了解 Redis 常用数据结构与缓存穿透处理。
                - 了解 Git、Linux 常用命令与 Docker 基础使用；了解多线程与线程池的基本使用。

                自我评价
                学习能力强，习惯写文档与复盘；在团队中负责过后端协作与代码评审，能够主动推动问题闭环。
                """.stripIndent();

        Map<String, Object> parsed = new LinkedHashMap<>();
        parsed.put("summary", "计算机科学与技术本科在读，有订单中心实习与两个完整后端项目经验，熟悉 Spring Boot + MyBatis + MySQL + Redis。");
        parsed.put("education", "2024.09 - 2028.06  信阳学院  计算机科学与技术  本科\n主修：数据结构、操作系统、计算机网络、数据库原理；GPA 4.2/5.0，校级奖学金两次。");
        parsed.put("experiences", "2025.07 - 2025.09  云栖数据科技有限公司  Java 开发实习生\n- 参与订单中心重构，使用 Spring Boot + MyBatis 实现订单查询与导出接口，基于 Redis 缓存热点数据，接口平均响应从 420ms 降至 160ms。\n- 编写 MySQL 慢查询分析文档，为订单表增加联合索引，批量导出任务耗时缩短约 60%。");
        parsed.put("projects", "校园二手交易平台（2025.03 - 2025.06） 后端负责人\n- 技术栈：Spring Boot、Spring MVC、MyBatis、MySQL、Redis、JWT，前端 Vue 3 + Element Plus。\n- 负责商品发布、搜索、订单与收藏模块，设计 12 张数据表，使用 MyBatis 动态 SQL 完成多条件筛选；使用 JWT + 拦截器实现登录鉴权。\n实验室设备预约系统（2024.09 - 2025.01） 独立开发\n- 使用 Spring Boot + MyBatis + MySQL 实现设备预约、冲突校验与审批流；用 Docker Compose 编排 MySQL 与后端服务。");
        List<Map<String, Object>> parsedSkills = new ArrayList<>();
        for (SkillNormalizer.Extracted e : skillNormalizer.extractFromText(raw)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", e.skill().getName());
            m.put("evidence", e.evidence());
            parsedSkills.add(m);
        }
        parsed.put("skills", parsedSkills);

        Resume resume = new Resume();
        resume.setUserId(uid);
        resume.setTitle("Java 后端实习-主简历");
        resume.setVersionNo(1);
        resume.setIsDefault(1);
        resume.setOriginalFileName("");
        resume.setFilePath("");
        resume.setRawText(raw);
        resume.setParsedJson(objectMapper.writeValueAsString(parsed));
        resume.setContentHash(HashUtil.sha256(raw));
        resume.setParseStatus("PARSED");
        resumeMapper.insert(resume);
        Long resumeId = resume.getId();
        List<ResumeSkill> rsRows = new ArrayList<>();
        for (Map<String, Object> sm : parsedSkills) {
            ResumeSkill rs = new ResumeSkill();
            rs.setResumeId(resumeId);
            Skill sk = skillNormalizer.match(String.valueOf(sm.get("name")));
            rs.setSkillId(sk == null ? null : sk.getId());
            rs.setRawName(String.valueOf(sm.get("name")));
            rs.setEvidenceText(String.valueOf(sm.get("evidence")));
            rs.setSource("MANUAL");
            rsRows.add(rs);
        }
        if (!rsRows.isEmpty()) resumeSkillMapper.insertBatch(rsRows);

        // ---------------- 岗位 + 投递 + 面试 + 分析 ----------------
        LocalDateTime now = LocalDateTime.now();

        String jd1 = """
                岗位职责：
                1. 参与公司 SaaS 订单中心的后端开发，编写高质量 Java 代码；
                2. 负责接口设计、文档编写与单元测试，配合前端完成联调。
                任职要求：
                1. 本科及以上学历，计算机相关专业，2026 届毕业生优先；
                2. 熟悉 Java 基础，掌握面向对象、集合与多线程基本知识；
                3. 熟悉 Spring Boot、Spring MVC、MyBatis 框架，有完整项目经验；
                4. 熟悉 MySQL，了解索引、事务，能够编写复杂查询；
                5. 了解 Redis 常用数据结构与缓存使用场景；
                6. 熟悉 Git、Linux 常用命令，具备良好的编码习惯；
                7. 有良好的沟通能力和团队协作意识，学习能力强。
                加分项：
                1. 了解 JVM 调优或 Docker 优先；
                2. 有开源项目、技术博客或竞赛经历优先。
                """;
        Long job1 = seedJob(uid, resumeId, "云杉科技", "Java 后端开发实习生", "杭州", 4000, 6000, jd1,
                "INTERVIEW", now.plusDays(1).withHour(20).withMinute(0).withSecond(0).withNano(0), "准备一面：复盘项目与 Java 基础", "",
                List.of(new Ev(-6, 10, 0, null, "TO_APPLY", "创建岗位，加入待投递"),
                        new Ev(-6, 10, 30, "TO_APPLY", "APPLIED", "通过内推投递简历"),
                        new Ev(-2, 15, 0, "APPLIED", "INTERVIEW", "HR 约面：一面")),
                List.of(new Mtg(2, 14, 0, 1, "视频面试", "PENDING", "准备项目难点与 MySQL 索引，提前 10 分钟进入会议")));

        String jd2 = """
                职位描述：
                负责用户增长相关系统的后端开发，参与活动配置、优惠券与数据报表接口的实现。
                任职要求：
                1. 本科及以上学历，计算机相关专业；
                2. 扎实的 Java 基础，熟悉集合、异常、多线程与 JVM 基本概念；
                3. 熟悉 Spring Boot、MyBatis，了解 RESTful API 设计规范；
                4. 熟悉 MySQL，掌握常用 SQL 与索引优化；
                5. 了解 Redis、消息队列的使用；
                6. 具备良好的学习能力与团队协作能力。
                加分项：
                1. 熟悉 Docker、Linux 部署优先；
                2. 有数据分析或大模型应用经验优先。
                """;
        seedJob(uid, resumeId, "拾光互动", "Java 开发实习生（增长业务）", "杭州", 5000, 7000, jd2,
                "TO_APPLY", now.plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0), "按 JD 定制简历并投递", "",
                List.of(new Ev(-1, 11, 0, null, "TO_APPLY", "创建岗位，加入待投递")), List.of());

        String jd3 = """
                岗位职责：
                参与数据平台接口与任务调度系统开发，负责数据服务 API、权限管理与日志监控模块。
                任职要求：
                1. 本科及以上学历，计算机、软件工程相关专业；
                2. 熟悉 Java 编程，掌握 Spring Boot、Spring MVC、MyBatis；
                3. 熟悉 MySQL，了解事务隔离级别与索引原理；
                4. 了解 Linux 环境与常用命令，能够编写 Shell 脚本优先；
                5. 了解消息队列（Kafka 或 RabbitMQ）的基本原理；
                6. 了解 Docker 容器化部署；
                7. 具备较强的问题分析能力与沟通能力。
                加分项：
                1. 有 Python 数据处理经验优先；
                2. 了解 Elasticsearch 优先。
                """;
        seedJob(uid, resumeId, "星桥数据", "后端开发实习生（数据平台）", "上海", 6000, 8000, jd3,
                "WRITTEN_TEST", now.plusDays(1).withHour(20).withMinute(0).withSecond(0).withNano(0), "完成在线笔试（限时 90 分钟）", "",
                List.of(new Ev(-4, 14, 0, null, "TO_APPLY", "创建岗位，加入待投递"),
                        new Ev(-3, 10, 0, "TO_APPLY", "APPLIED", "官网投递简历"),
                        new Ev(-1, 18, 0, "APPLIED", "WRITTEN_TEST", "收到在线笔试链接")),
                List.of());

        String jd4 = """
                岗位职责：
                1. 负责工业物联网平台后端服务的设计与开发；
                2. 参与系统性能优化、线上问题排查与技术文档沉淀。
                任职要求：
                1. 本科及以上学历，计算机相关专业，有实习经验优先；
                2. 熟悉 Java，理解 JVM 内存模型与垃圾回收机制；
                3. 熟练掌握 Spring Boot、Spring MVC、MyBatis，了解微服务架构；
                4. 熟悉 MySQL，能够进行慢查询分析与索引优化；
                5. 熟悉 Redis 缓存设计，了解缓存穿透、击穿、雪崩的解决方案；
                6. 了解消息队列与多线程编程，有高并发场景实践经验优先；
                7. 良好的团队协作与沟通能力，责任心强。
                加分项：
                1. 熟悉 Docker、Linux 运维优先；
                2. 有 Kubernetes 或 Spring Cloud 经验优先。
                """;
        seedJob(uid, resumeId, "青柠智造", "初级 Java 工程师", "杭州", 8000, 12000, jd4,
                "OFFER", now.plusDays(2).withHour(11).withMinute(0).withSecond(0).withNano(0), "对比 Offer，确认入职意向", "",
                List.of(new Ev(-18, 10, 0, null, "TO_APPLY", "创建岗位，加入待投递"),
                        new Ev(-16, 9, 30, "TO_APPLY", "APPLIED", "官网投递简历"),
                        new Ev(-12, 17, 0, "APPLIED", "WRITTEN_TEST", "完成性格测评与笔试"),
                        new Ev(-9, 16, 0, "WRITTEN_TEST", "INTERVIEW", "收到一面邀请"),
                        new Ev(-3, 16, 0, "INTERVIEW", "OFFER", "收到实习 Offer，已进入意向确认")),
                List.of(new Mtg(-5, 14, 0, 2, "现场面试", "PASSED", "技术负责人面，重点聊了订单中心重构与索引优化")));

        String jd5 = """
                岗位职责：
                参与离线数据仓库与实时计算任务开发，负责数据清洗、ETL 与报表产出。
                任职要求：
                1. 本科及以上学历，计算机相关专业；
                2. 熟悉 Hadoop、Hive、Spark 等大数据组件，了解 MapReduce 原理；
                3. 熟悉 Scala 或 Python，能够编写数据处理脚本；
                4. 熟悉 Kafka、Flink 实时计算优先；
                5. 有数据仓库建模经验，了解维度建模；
                6. 良好的沟通能力与团队协作意识。
                加分项：
                1. 有大数据竞赛或实习经历优先。
                """;
        seedJob(uid, resumeId, "青禾数据", "大数据开发实习生", "南京", 4000, 6000, jd5,
                "REJECTED", null, "", "岗位方向偏向大数据，匹配度不足",
                List.of(new Ev(-15, 10, 0, null, "TO_APPLY", "创建岗位，加入待投递"),
                        new Ev(-14, 11, 0, "TO_APPLY", "APPLIED", "投递简历"),
                        new Ev(-11, 10, 0, "APPLIED", "WRITTEN_TEST", "完成线上基础笔试"),
                        new Ev(-8, 17, 0, "WRITTEN_TEST", "INTERVIEW", "收到视频面试邀请"),
                        new Ev(-5, 16, 0, "INTERVIEW", "REJECTED", "标记为未通过：大数据方向匹配度不足")),
                List.of(new Mtg(-8, 15, 0, 1, "视频面试", "FAILED", "大数据组件了解不足，面试官建议先补充数仓基础")));

        for (Long jobId : List.of(job1)) {
            log.debug("seed first job {}", jobId);
        }
    }

    private Long seedJob(Long userId, Long resumeId, String company, String title, String city,
                         Integer salaryMin, Integer salaryMax, String jdRaw, String targetStage,
                         LocalDateTime nextActionAt, String nextActionNote, String closedReason,
                         List<Ev> events, List<Mtg> meetings) throws Exception {
        Job job = new Job();
        job.setUserId(userId);
        job.setCompany(company);
        job.setJobTitle(title);
        job.setCity(city);
        job.setSalaryMin(salaryMin);
        job.setSalaryMax(salaryMax);
        job.setSourceUrl("");
        job.setJdRaw(jdRaw.stripIndent().trim());
        job.setJdHash(HashUtil.sha256(job.getJdRaw()));
        job.setParseStatus("PARSED");
        jobMapper.insert(job);
        Long jobId = job.getId();

        Map<String, Object> parsed = ruleEngine.parseJob(job.getJdRaw());
        List<JobRequirement> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (parsed.get("requirements") instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> m) || rows.size() >= 24) continue;
                String content = m.get("content") == null ? "" : String.valueOf(m.get("content")).trim();
                String skillRaw = m.get("skill") == null ? "" : String.valueOf(m.get("skill")).trim();
                if (content.isBlank()) continue;
                String reqType = "NICE".equalsIgnoreCase(String.valueOf(m.get("reqType"))) ? "NICE" : "MUST";
                String category = String.valueOf(m.get("category")).toUpperCase(Locale.ROOT);
                Skill skill = skillNormalizer.match(skillRaw);
                if (skill != null) category = "SKILL";
                double weight = 3.0;
                if (m.get("weight") instanceof Number n) weight = Math.max(0.5, Math.min(5.0, n.doubleValue()));
                String key = reqType + "|" + (skill != null ? "S" + skill.getId() : "T" + content.toLowerCase(Locale.ROOT));
                if (!seen.add(key)) continue;
                JobRequirement r = new JobRequirement();
                r.setJobId(jobId);
                r.setReqType(reqType);
                r.setCategory(category);
                r.setSkillId(skill == null ? null : skill.getId());
                r.setContent(content.length() > 300 ? content.substring(0, 300) : content);
                r.setWeight(BigDecimal.valueOf(weight));
                r.setSortNo(rows.size() + 1);
                rows.add(r);
            }
        }
        if (rows.isEmpty()) throw new IllegalStateException("seed JD parse produced no requirements: " + company);
        requirementMapper.insertBatch(rows);
        job.setJdHash(computeHash(job));
        jobMapper.updateHash(jobId, job.getJdHash());

        Application app = new Application();
        app.setUserId(userId);
        app.setJobId(jobId);
        app.setResumeId(resumeId);
        app.setStage(targetStage);
        app.setNextActionAt(nextActionAt);
        app.setNextActionNote(nextActionNote == null ? "" : nextActionNote);
        app.setClosedReason(closedReason == null ? "" : closedReason);
        LocalDateTime appliedAt = null;
        for (Ev ev : events) {
            if ("APPLIED".equals(ev.to())) {
                appliedAt = LocalDate.now().plusDays(ev.day()).atTime(ev.hour(), ev.minute());
                break;
            }
        }
        app.setAppliedAt(appliedAt);
        applicationMapper.insert(app);

        for (Ev ev : events) {
            ApplicationEvent ae = new ApplicationEvent();
            ae.setApplicationId(app.getId());
            ae.setFromStage(ev.from());
            ae.setToStage(ev.to());
            ae.setNote(ev.note());
            ae.setHappenedAt(LocalDate.now().plusDays(ev.day()).atTime(ev.hour(), ev.minute()));
            applicationMapper.insertEvent(ae);
        }
        for (Mtg mt : meetings) {
            Interview it = new Interview();
            it.setApplicationId(app.getId());
            it.setUserId(userId);
            it.setRoundNo(mt.round());
            it.setInterviewTime(LocalDate.now().plusDays(mt.day()).atTime(mt.hour(), mt.minute()));
            it.setFormat(mt.format());
            it.setNotes(mt.notes());
            it.setResult(mt.result());
            interviewMapper.insert(it);
        }

        // 规则引擎同步生成一份演示分析（不会调用任何 AI）
        Resume resume = resumeMapper.findById(resumeId);
        MatchAnalysis ma = new MatchAnalysis();
        ma.setUserId(userId);
        ma.setJobId(jobId);
        ma.setResumeId(resumeId);
        ma.setStatus("PROCESSING");
        ma.setPromptVersion("v1");
        ma.setJdHash(job.getJdHash());
        ma.setResumeHash(resume.getContentHash());
        ma.setModel("rule-engine");
        ma.setEngine("RULE");
        matchMapper.insertAnalysis(ma);
        analysisWorker.executeNow(ma.getId(), true);
        return jobId;
    }

    private String computeHash(Job job) {
        List<JobRequirement> rows = new ArrayList<>(requirementMapper.listByJob(job.getId()));
        rows.sort(Comparator.comparing(r -> r.getId() == null ? 0L : r.getId()));
        StringBuilder sb = new StringBuilder(job.getJdRaw() == null ? "" : job.getJdRaw()).append("||");
        for (JobRequirement r : rows) {
            sb.append(r.getReqType()).append('|').append(r.getCategory()).append('|')
                    .append(r.getSkillId() == null ? "" : r.getSkillId()).append('|')
                    .append(r.getContent()).append('|').append(r.getWeight()).append(';');
        }
        return HashUtil.sha256(sb.toString());
    }
}
