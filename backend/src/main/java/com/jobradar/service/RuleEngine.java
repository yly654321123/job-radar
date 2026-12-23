package com.jobradar.service;

import com.jobradar.model.Job;
import com.jobradar.model.JobRequirement;
import com.jobradar.model.MatchItem;
import com.jobradar.model.PrepQuestion;
import com.jobradar.model.Resume;
import com.jobradar.model.Skill;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 本地规则引擎：未配置 AI 或 AI 调用失败时的降级方案，保证系统始终可用。
 */
@Component
@RequiredArgsConstructor
public class RuleEngine {
    private final SkillNormalizer skillNormalizer;

    // ---------------- 简历解析（规则） ----------------
    public Map<String, Object> parseResume(String rawText) {
        String text = rawText == null ? "" : rawText;
        String[] lines = text.split("\\r?\\n");
        StringBuilder edu = new StringBuilder();
        StringBuilder exp = new StringBuilder();
        StringBuilder proj = new StringBuilder();
        StringBuilder other = new StringBuilder();
        String mode = "other";
        for (String raw : lines) {
            String t = raw.strip();
            if (t.isEmpty()) continue;
            String low = t.toLowerCase();
            if (low.matches("^(教育|教育背景|教育经历).*") && t.length() <= 20) { mode = "edu"; continue; }
            if (low.matches("^(实习|工作|工作经历|实习经历|实践经历|工作\\s*/\\s*实习经历).*") && t.length() <= 24) { mode = "exp"; continue; }
            if (low.matches("^(项目|项目经历|项目经验|主要项目).*") && t.length() <= 24) { mode = "proj"; continue; }
            if (low.matches("^(专业技能|技能|技能清单|技术栈|个人技能|技能特长).*") && t.length() <= 24) { mode = "skill"; continue; }
            if (low.matches("^(自我评价|个人总结|个人简介|基本信息|联系方式).*") && t.length() <= 24) { mode = "other"; continue; }
            switch (mode) {
                case "edu" -> edu.append(t).append('\n');
                case "exp" -> exp.append(t).append('\n');
                case "proj" -> proj.append(t).append('\n');
                case "skill" -> other.append(t).append('\n');
                default -> {
                    if (t.matches(".*(大学|学院|本科|硕士|博士|大专|GPA|专业：).*")) edu.append(t).append('\n');
                    else if (t.matches(".*(实习|任职|公司|岗位：|职责：).*")) exp.append(t).append('\n');
                    else if (t.matches(".*(项目|系统|平台|负责|实现|开发).*")) proj.append(t).append('\n');
                    else other.append(t).append('\n');
                }
            }
        }
        String summary = text.replaceAll("\\s+", " ").trim();
        if (summary.length() > 80) summary = summary.substring(0, 80) + "…";

        List<Map<String, Object>> skills = new ArrayList<>();
        for (SkillNormalizer.Extracted e : skillNormalizer.extractFromText(text)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", e.skill().getName());
            m.put("evidence", e.evidence());
            skills.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", summary);
        out.put("education", limit(edu.toString(), 900));
        out.put("experiences", limit(exp.toString(), 1200));
        out.put("projects", limit((proj.length() > 0 ? proj.toString() : other.toString()), 1500));
        out.put("skills", skills);
        return out;
    }

    // ---------------- JD 解析（规则） ----------------
    public Map<String, Object> parseJob(String rawText) {
        String text = rawText == null ? "" : rawText;
        // 不少招聘页把 JD 挤成一行，用「1、」「2.」「（3）」编号，先按编号换行再逐条抽要求
        text = text.replaceAll("[（(]\\s*(\\d{1,2})\\s*[)）]", "\n$1、");
        text = text.replaceAll("(?<![0-9\\n])(\\d{1,2})\\s*[、.．]\\s*(?!\\d)", "\n$1、");
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\\r?\\n")) {
            String t = cleanBullet(line);
            if (t.length() >= 4) lines.add(t);
        }
        if (lines.size() <= 1) {
            for (String seg : text.split("(?<=[。；;])")) {
                String t = cleanBullet(seg);
                if (t.length() >= 6) lines.add(t);
            }
        }
        List<Map<String, Object>> reqs = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int count = 0;
        boolean skipMetaValue = false;
        for (String content : lines) {
            if (count >= 16) break;
            if (isNoiseLine(content)) { skipMetaValue = false; continue; }
            if (isSectionHeader(content)) {
                skipMetaValue = isMetaHeader(content);
                continue;
            }
            // 工作地点/投递方式等小标题后的取值行（如「广东惠州」）不是岗位能力要求
            if (skipMetaValue) { skipMetaValue = false; continue; }
            boolean nice = content.matches(".*(加分|优先|更佳|最好|bonus|plus).*");
            String trimmed = content.length() > 200 ? content.substring(0, 200) : content;
            List<Skill> skills = skillNormalizer.mentioned(trimmed);
            if (!skills.isEmpty()) {
                for (Skill s : skills) {
                    if (count >= 16) break;
                    String key = (nice ? "N" : "M") + "S" + s.getId();
                    if (!seen.add(key)) continue;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("reqType", nice ? "NICE" : "MUST");
                    m.put("category", "SKILL");
                    m.put("skill", s.getName());
                    m.put("content", skillSentence(trimmed, s));
                    m.put("weight", nice ? 1.5 : 4.0);
                    reqs.add(m);
                    count++;
                }
                continue;
            }
            String category = classify(content);
            String key = (nice ? "N" : "M") + "T" + hashText(content);
            if (!seen.add(key)) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reqType", nice ? "NICE" : "MUST");
            m.put("category", category);
            m.put("skill", "");
            m.put("content", trimmed);
            m.put("weight", nice ? 1.5 : ("SOFT".equals(category) ? 2.5 : 3.0));
            reqs.add(m);
            count++;
        }
        if (reqs.isEmpty()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("reqType", "MUST");
            m.put("category", "OTHER");
            m.put("skill", "");
            m.put("content", limit(text.trim(), 200));
            m.put("weight", 3.0);
            reqs.add(m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("requirements", reqs);
        return out;
    }

    /** 带【】标题的栏目行，以及纯栏目行，都不应作为岗位要求。 */
    private boolean isSectionHeader(String t) {
        String bare = t.replaceAll("^[【\\[（(]", "").replaceAll("[】\\]）)]$", "").replaceAll("\\d+$", "").strip();
        if (bare.length() > 16) return false;
        return bare.matches(".*(岗位职责|职位描述|岗位要求|任职要求|专业要求|工作地点|公司简介|关于我们"
                + "|福利待遇|薪资福利|投递路径|应聘方式|联系方式|简历投递|招聘人数|其他说明|注意事项).*")
                || bare.matches("^(岗位职责|职位描述|岗位要求|任职要求|福利待遇|薪资福利|工作地点|公司简介|关于我们)$");
    }

    /** 这些栏目后紧跟的是地点/邮箱/链接等取值，不是能力要求，只跳过紧邻的一行。 */
    private boolean isMetaHeader(String t) {
        return t.contains("工作地点") || t.contains("投递路径") || t.contains("联系方式")
                || t.contains("公司简介") || t.contains("关于我们") || t.contains("福利待遇")
                || t.contains("薪资福利") || t.contains("招聘人数") || t.contains("其他说明") || t.contains("注意事项");
    }

    private boolean isNoiseLine(String t) {
        return t.matches(".*(邮箱\\s*[:：]|网申链接|投递路径|请注明|https?://|[\\w.+-]+@[\\w.-]+\\.[A-Za-z]{2,}).*");
    }

    private String skillSentence(String line, Skill s) {
        String evidence = skillNormalizer.evidenceFor(line, s);
        String base = evidence.isBlank() ? line : evidence;
        return base.length() > 180 ? base.substring(0, 180) : base;
    }

    private String classify(String content) {
        if (content.matches(".*(本科|硕士|博士|大专|统招|学历|院校|GPA|专业(相关|类|要求|等|不限|：|:|，|,|。|；|;|$)).*")) return "EDUCATION";
        if (content.matches(".*(年经验|年.*经验|工作经验|实习经验|工作经历|从业).*")) return "EXPERIENCE";
        if (content.matches(".*(证书|认证|CET|四六级|英语|软考|资格证).*")) return "CERTIFICATE";
        if (content.matches(".*(沟通|团队|协作|责任心|抗压|学习能力|积极主动|逻辑思维|表达).*")) return "SOFT";
        return "OTHER";
    }

    private String cleanBullet(String raw) {
        if (raw == null) return "";
        String t = raw.strip();
        t = t.replaceFirst("^[•·●▪◦\\-*–—>≥✓]+\\s*", "");
        t = t.replaceFirst("^\\d+\\s*[.、)）]\\s*", "");
        t = t.replaceFirst("^[（(]\\d+[)）]\\s*", "");
        return t.strip();
    }

    private String hashText(String s) {
        return Integer.toHexString(s.hashCode());
    }

    private String limit(String s, int max) {
        if (s == null) return "";
        String t = s.strip();
        return t.length() > max ? t.substring(0, max) : t;
    }

    // ---------------- 匹配分析（规则） ----------------
    public List<MatchItem> matchItems(Resume resume, List<JobRequirement> reqs) {
        List<MatchItem> items = new ArrayList<>();
        List<Skill> skills = skillNormalizer.allSkills();
        Map<Long, Skill> skillMap = new HashMap<>();
        for (Skill s : skills) skillMap.put(s.getId(), s);
        String raw = resume.getRawText() == null ? "" : resume.getRawText();

        for (JobRequirement req : reqs) {
            MatchItem it = new MatchItem();
            it.setRequirementId(req.getId());
            it.setWeight(req.getWeight() == null ? BigDecimal.valueOf("MUST".equals(req.getReqType()) ? 3.0 : 1.5) : req.getWeight());
            it.setReqType(req.getReqType());
            it.setReqContent(req.getContent());
            it.setReqCategory(req.getCategory());

            Skill skill = req.getSkillId() == null ? null : skillMap.get(req.getSkillId());
            if (skill == null && req.getContent() != null) {
                List<Skill> ms = skillNormalizer.mentioned(req.getContent());
                if (!ms.isEmpty()) skill = ms.get(0);
            }

            if (skill != null) {
                String alias = skillNormalizer.findMatchedAlias(raw, skill);
                if (alias != null) {
                    it.setMatchLevel("MATCH");
                    it.setEvidenceQuote(skillNormalizer.evidenceFor(raw, skill));
                    it.setEvidenceVerified(1);
                    it.setGapAdvice("");
                } else {
                    it.setMatchLevel("GAP");
                    it.setEvidenceQuote("");
                    it.setEvidenceVerified(0);
                    it.setGapAdvice("简历中未体现「" + skill.getName() + "」相关经历，建议补充对应项目、课程实践或技能说明。");
                }
            } else {
                fillNonSkill(it, req, raw);
            }
            items.add(it);
        }
        return items;
    }

    private void fillNonSkill(MatchItem it, JobRequirement req, String raw) {
        String content = req.getContent() == null ? "" : req.getContent();
        String category = req.getCategory() == null ? "OTHER" : req.getCategory();
        String shown = content.length() > 40 ? content.substring(0, 40) + "…" : content;
        switch (category) {
            case "EDUCATION" -> {
                // 学历门槛要和简历里的最高学历比：要求硕士、简历是本科，不能算匹配
                int need = degreeLevel(content);
                int mine = degreeLevel(raw);
                String eduHit = firstHit(raw, "大学", "学院", "本科", "硕士", "博士", "大专", "专科", "高职", "研究生", "在读");
                if (need < 0 || content.contains("不限")) {
                    if (eduHit != null) {
                        it.setMatchLevel("MATCH"); it.setEvidenceQuote(sentenceOf(raw, eduHit)); it.setEvidenceVerified(1); it.setGapAdvice("");
                    } else {
                        it.setMatchLevel("GAP"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                        it.setGapAdvice("建议在简历中补充教育背景（学校、专业、学历、时间）。");
                    }
                } else if (mine < 0) {
                    if (eduHit != null) {
                        it.setMatchLevel("PARTIAL"); it.setEvidenceQuote(sentenceOf(raw, eduHit)); it.setEvidenceVerified(1);
                        it.setGapAdvice("岗位要求" + degreeName(need) + "及以上，简历有教育背景但未写明学历，建议补充学历与毕业时间。");
                    } else {
                        it.setMatchLevel("GAP"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                        it.setGapAdvice("建议在简历中补充教育背景（学校、专业、学历、时间）。");
                    }
                } else if (mine >= need) {
                    // 学历达标后还要看专业是否对口：岗位写了具体专业方向，而教育背景里完全没有对应关键词时降为部分匹配
                    List<String> majors = requiredMajors(content);
                    String edu = eduText(raw);
                    boolean majorMismatch = !majors.isEmpty() && majorKnown(edu)
                            && majors.stream().noneMatch(edu::contains);
                    if (majorMismatch) {
                        it.setMatchLevel("PARTIAL");
                        it.setEvidenceQuote(sentenceOf(raw, eduHit));
                        it.setEvidenceVerified(1);
                        it.setGapAdvice("岗位要求" + String.join("、", majors) + "等相关专业，你的教育背景未直接体现该专业；"
                                + "若课程或项目相关可在简历中强调，否则建议关注专业更对口的岗位。");
                    } else {
                        it.setMatchLevel("MATCH"); it.setEvidenceQuote(sentenceOf(raw, eduHit)); it.setEvidenceVerified(1); it.setGapAdvice("");
                    }
                } else {
                    it.setMatchLevel("GAP"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                    it.setGapAdvice("岗位要求" + degreeName(need) + "及以上，你的最高学历为" + degreeName(mine)
                            + "，建议关注学历要求匹配的岗位，或用项目与实习成果补足。");
                }
            }
            case "EXPERIENCE" -> {
                String line = evidenceLine(raw, "负责", "参与", "实习", "工作", "项目", "实践");
                if (line != null) {
                    it.setMatchLevel("PARTIAL"); it.setEvidenceQuote(line); it.setEvidenceVerified(1);
                    it.setGapAdvice("有相关实践，但需写清时长、职责与可量化成果，建议用 STAR 法则重写。");
                } else {
                    it.setMatchLevel("GAP"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                    it.setGapAdvice("补充与岗位相关的实习或项目经历，并写明你的职责与成果。");
                }
            }
            case "CERTIFICATE" -> {
                String hit = firstHit(raw, "CET", "四六级", "英语", "证书", "软考", "认证", "普通话");
                if (hit != null) {
                    it.setMatchLevel("MATCH"); it.setEvidenceQuote(sentenceOf(raw, hit)); it.setEvidenceVerified(1); it.setGapAdvice("");
                } else {
                    it.setMatchLevel("GAP"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                    it.setGapAdvice("如已取得相关证书请在简历中补充；若暂无，可说明正在准备。");
                }
            }
            case "SOFT" -> {
                String hit = firstHit(raw, "沟通", "团队", "协作", "负责", "组织", "学习", "推动", "积极性");
                if (hit != null) {
                    it.setMatchLevel("MATCH"); it.setEvidenceQuote(sentenceOf(raw, hit)); it.setEvidenceVerified(1); it.setGapAdvice("");
                } else {
                    it.setMatchLevel("PARTIAL"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                    it.setGapAdvice("简历中缺少软素质的直接例证，建议在经历中补充协作、推动或沟通的具体事例。");
                }
            }
            default -> {
                // 只从正文经历里找证据，首行的「姓名 | 求职意向」不能当依据
                String line = evidenceLine(raw, "负责", "参与", "实现", "设计", "优化", "编写", "完成", "开发", "使用");
                if (line != null) {
                    it.setMatchLevel("PARTIAL"); it.setEvidenceQuote(line); it.setEvidenceVerified(1);
                    it.setGapAdvice("建议对照要求「" + shown + "」补充更直接的项目证据。");
                } else {
                    it.setMatchLevel("GAP"); it.setEvidenceQuote(""); it.setEvidenceVerified(0);
                    it.setGapAdvice("简历未体现「" + shown + "」，建议补充相关实践或说明可迁移能力。");
                }
            }
        }
    }

    /** 学历层次：博士 5 > 硕士 4 > 本科 3 > 大专 2；识别不出返回 -1。 */
    private int degreeLevel(String text) {
        if (text == null) return -1;
        if (text.contains("博士")) return 5;
        if (text.contains("硕士") || text.contains("研究生")) return 4;
        if (text.contains("本科")) return 3;
        if (text.contains("大专") || text.contains("专科") || text.contains("高职")) return 2;
        return -1;
    }

    private String degreeName(int level) {
        return switch (level) {
            case 5 -> "博士";
            case 4 -> "硕士";
            case 3 -> "本科";
            case 2 -> "大专";
            default -> "不限";
        };
    }

    /** 常见专业方向关键词：只用于识别「学历达标但专业明显不对口」的场景，识别不出时不做惩罚。 */
    private static final String[] MAJOR_KEYWORDS = {
            "计算机", "软件", "网络", "信息安全", "数据", "人工智能", "电子信息", "电子", "通信",
            "自动化", "电气", "机械", "机电", "测控", "仪器", "材料", "化工", "化学", "能源", "动力",
            "车辆", "土木", "建筑", "物理", "数学", "统计", "物联网", "微电子", "集成电路", "芯片",
            "光电", "生物", "医学", "药学", "管理", "财务", "会计", "金融", "经济", "贸易", "英语",
            "设计", "工业工程", "物流", "食品", "环境", "水利", "测绘", "遥感", "航空", "航天",
            "船舶", "冶金", "采矿", "石油", "纺织", "包装", "印刷"
    };

    /** 从学历要求中提取提到的专业方向（忽略「专业不限」；没有提到专业时返回空列表）。 */
    private List<String> requiredMajors(String content) {
        List<String> out = new ArrayList<>();
        if (content == null || !content.contains("专业")) return out;
        if (content.contains("专业不限") || content.contains("不限专业")) return out;
        for (String clause : content.split("[，,。；;\\n]")) {
            if (!clause.contains("专业")) continue;
            for (String kw : MAJOR_KEYWORDS) {
                if (clause.contains(kw) && !out.contains(kw)) out.add(kw);
            }
        }
        return out;
    }

    /** 简历里能体现教育背景的文本：学校/学历所在行以及单独成行的「专业：xxx」。 */
    private String eduText(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (String line : raw.split("\\r?\\n")) {
            String t = line.strip();
            if (t.isEmpty()) continue;
            if (t.matches(".*(大学|学院|本科|硕士|博士|大专|专科|高职|学历|GPA|在读|研究生).*")
                    || t.matches("^专业[：:].*")) {
                sb.append(t).append('\n');
            }
        }
        return sb.toString();
    }

    /** 教育背景里能否识别出专业方向；全英文或未写专业时返回 false，不做专业判断。 */
    private boolean majorKnown(String edu) {
        for (String kw : MAJOR_KEYWORDS) {
            if (edu.contains(kw)) return true;
        }
        return false;
    }

    private String firstHit(String text, String... words) {
        for (String w : words) {
            if (text.contains(w)) return w;
        }
        return null;
    }

    private String sentenceOf(String text, String word) {
        for (String seg : text.split("[。\\n\\r；;！!？?]+")) {
            String t = seg.trim();
            if (t.contains(word)) return t.length() > 280 ? t.substring(0, 280) : t;
        }
        return "";
    }

    /** 在正文段落里找第一句包含任一动作词的经历描述；姓名/求职意向这类抬头行不当证据。 */
    private String evidenceLine(String text, String... words) {
        for (String seg : text.split("\\r?\\n")) {
            String t = seg.strip();
            if (t.isEmpty() || isHeaderLine(t) || t.length() < 12) continue;
            for (String w : words) {
                if (t.contains(w)) return limit(t, 280);
            }
        }
        return null;
    }

    private boolean isHeaderLine(String t) {
        return t.contains("|") || t.contains("｜")
                || (t.length() <= 24 && (t.contains("求职意向") || t.contains("应聘") || t.contains("简历")));
    }

    // ---------------- 面试题生成（规则） ----------------
    public List<PrepQuestion> generateQuestions(Job job, List<MatchItem> items) {
        List<PrepQuestion> out = new ArrayList<>();
        int gapCount = 0;
        int techCount = 0;
        for (MatchItem it : items) {
            if (gapCount < 2 && "GAP".equals(it.getMatchLevel())) {
                PrepQuestion q = baseQuestion("GAP");
                String label = it.getReqContent() == null ? "该项要求" : it.getReqContent();
                q.setQuestion("岗位要求「" + shorten(label, 60) + "」，而你的简历里暂未体现直接证据。如果面试官追问，你会如何回应并证明自己可以胜任？");
                q.setAnswerOutline("1. 诚实承认当前差距，不虚构经历；\n2. 关联可迁移的项目/课程经历，说明你已经具备的基础；\n3. 给出具体的补齐计划（练习项目、系统学习、实践产出）；\n4. 表达入职后如何快速验证与迭代。");
                out.add(q);
                gapCount++;
            }
            if (techCount < 2 && "MUST".equals(it.getReqType()) && "MATCH".equals(it.getMatchLevel())) {
                PrepQuestion q = baseQuestion("TECH");
                String label = it.getSkillName() != null && !it.getSkillName().isBlank() ? it.getSkillName() : shorten(it.getReqContent(), 50);
                q.setQuestion("请结合你的项目经历，说明你对「" + label + "」的理解，以及在实际开发中是如何落地的？");
                q.setAnswerOutline("1. 一句话说明它解决什么问题；\n2. 结合简历项目讲使用场景与你的具体职责；\n3. 讲一个遇到的坑或优化点（现象 → 原因 → 方案 → 结果）；\n4. 补充适用边界或最佳实践。");
                out.add(q);
                techCount++;
            }
        }
        PrepQuestion proj = baseQuestion("PROJECT");
        proj.setQuestion("请挑选简历中最有代表性的项目，用两分钟介绍：项目目标、你的职责、技术选型、最大难点与量化结果。");
        proj.setAnswerOutline("按 STAR 组织：背景与目标 → 你的角色 → 关键动作与技术选择 → 可量化结果（性能/效率/用户数）→ 复盘改进。");
        out.add(proj);
        PrepQuestion behavior = baseQuestion("BEHAVIOR");
        behavior.setQuestion("请举一个你在团队协作中推动问题解决的例子，并说明如果重来一次你会怎么做。");
        behavior.setAnswerOutline("STAR 法则：情境 → 任务 → 行动（突出你的贡献）→ 结果与反思；准备 1 个冲突处理 + 1 个主动推进的例子。");
        out.add(behavior);
        String company = job == null ? "" : (job.getCompany() == null ? "" : job.getCompany());
        String title = job == null ? "" : (job.getJobTitle() == null ? "" : job.getJobTitle());
        if (!title.isBlank()) {
            PrepQuestion motivation = baseQuestion("BEHAVIOR");
            motivation.setQuestion("为什么想应聘" + (company.isBlank() ? "我们" : company) + "的「" + title + "」岗位？你觉得自己最匹配的三点是什么？");
            motivation.setAnswerOutline("1. 对公司/岗位的理解（结合 JD 与业务）；\n2. 三点匹配：技能证据 + 项目经历 + 个人特质，每点配一个事实；\n3. 表达学习意愿与能带来的价值。");
            out.add(motivation);
        }
        return out;
    }

    private PrepQuestion baseQuestion(String type) {
        PrepQuestion q = new PrepQuestion();
        q.setType(type);
        q.setSource("RULE");
        q.setMasteryStatus("NEW");
        return q;
    }

    private String shorten(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }
}
