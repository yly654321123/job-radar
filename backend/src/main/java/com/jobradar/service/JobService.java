package com.jobradar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.common.BizException;
import com.jobradar.common.HashUtil;
import com.jobradar.common.SqlLike;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.ApplicationMapper;
import com.jobradar.mapper.JobMapper;
import com.jobradar.mapper.JobRequirementMapper;
import com.jobradar.mapper.MatchMapper;
import com.jobradar.mapper.ResumeMapper;
import com.jobradar.model.Application;
import com.jobradar.model.ApplicationEvent;
import com.jobradar.model.Job;
import com.jobradar.model.JobRequirement;
import com.jobradar.model.MatchAnalysis;
import com.jobradar.model.Resume;
import com.jobradar.model.Skill;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class JobService {
    private final JobMapper jobMapper;
    private final JobRequirementMapper requirementMapper;
    private final ApplicationMapper applicationMapper;
    private final ResumeMapper resumeMapper;
    private final MatchMapper matchMapper;
    private final ResumeService resumeService;
    private final SkillNormalizer skillNormalizer;
    private final RuleEngine ruleEngine;
    private final AiService aiService;
    private final ObjectMapper objectMapper;

    private static final Set<String> CATEGORIES = Set.of("SKILL", "EXPERIENCE", "EDUCATION", "CERTIFICATE", "SOFT", "OTHER");

    public List<Job> list(Long userId, String q, String stage) {
        return jobMapper.listByUser(userId, SqlLike.escape(q), stage == null ? null : stage.trim());
    }

    @Transactional
    public Map<String, Object> create(Long userId, Requests.JobCreate req) {
        validateSalary(req.salaryMin(), req.salaryMax());
        Job job = new Job();
        job.setUserId(userId);
        job.setCompany(trim(req.company()));
        job.setJobTitle(trim(req.jobTitle()));
        job.setCity(trim(req.city()));
        job.setSalaryMin(req.salaryMin());
        job.setSalaryMax(req.salaryMax());
        job.setSourceUrl(trim(req.sourceUrl()));
        job.setJdRaw(req.jdRaw().trim());
        job.setJdHash(HashUtil.sha256(job.getJdRaw()));
        job.setParseStatus("PENDING");
        jobMapper.insert(job);

        Resume resume = null;
        try {
            resume = resumeService.getDefaultOrThrow(userId);
        } catch (BizException ignored) {
        }
        Application app = new Application();
        app.setUserId(userId);
        app.setJobId(job.getId());
        app.setResumeId(resume == null ? null : resume.getId());
        app.setStage("TO_APPLY");
        app.setNextActionNote("");
        app.setClosedReason("");
        applicationMapper.insert(app);
        ApplicationEvent ev = new ApplicationEvent();
        ev.setApplicationId(app.getId());
        ev.setFromStage(null);
        ev.setToStage("TO_APPLY");
        ev.setNote("创建岗位，加入待投递");
        applicationMapper.insertEvent(ev);

        runParse(job, true);
        return detail(userId, job.getId());
    }

    @Transactional
    public Map<String, Object> reparse(Long userId, Long jobId) {
        Job job = mustOwn(userId, jobId);
        runParse(job, true);
        return detail(userId, jobId);
    }

    @SuppressWarnings("unchecked")
    private void runParse(Job job, boolean fillMeta) {
        Map<String, Object> parsed = null;
        if (aiService.isAvailable()) {
            try {
                Map<String, Object> ai = aiService.parseJob(job.getUserId(), job.getJdRaw());
                if (ai != null && ai.get("requirements") instanceof List<?> l && !l.isEmpty()) parsed = ai;
            } catch (Exception e) {
                log.warn("AI JD parse failed, fallback to rule. {}", e.getMessage());
            }
        }
        if (parsed == null) parsed = ruleEngine.parseJob(job.getJdRaw());

        if (fillMeta) {
            boolean changed = false;
            if (job.getCompany() == null || job.getCompany().isBlank()) {
                String v = safe(parsed.get("company"));
                if (!v.isBlank()) { job.setCompany(limit(v, 120)); changed = true; }
            }
            if (job.getJobTitle() == null || job.getJobTitle().isBlank()) {
                String v = safe(parsed.get("title"));
                if (!v.isBlank()) { job.setJobTitle(limit(v, 120)); changed = true; }
            }
            if (job.getCity() == null || job.getCity().isBlank()) {
                String v = safe(parsed.get("city"));
                if (!v.isBlank()) { job.setCity(limit(v, 60)); changed = true; }
            }
            if (job.getSalaryMin() == null) {
                Integer v = asInt(parsed.get("salaryMin"));
                if (v != null && v > 0) { job.setSalaryMin(v); changed = true; }
            }
            if (job.getSalaryMax() == null) {
                Integer v = asInt(parsed.get("salaryMax"));
                if (v != null && v > 0) { job.setSalaryMax(v); changed = true; }
            }
            if (changed) jobMapper.updateFields(job);
        }

        Object reqObj = parsed.get("requirements");
        List<JobRequirement> rows = buildRows(job.getId(), reqObj instanceof List<?> l ? l : List.of());
        if (rows.isEmpty()) throw new BizException("未能解析出岗位要求，请检查 JD 内容后重试");
        replaceRequirements(job.getId(), rows);
        jobMapper.updateParseStatus(job.getId(), "PARSED");
    }

    private List<JobRequirement> buildRows(Long jobId, List<?> rawList) {
        List<JobRequirement> rows = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Object o : rawList) {
            if (rows.size() >= 24) break;
            if (!(o instanceof Map<?, ?> m)) continue;
            String content = limit(safe(m.get("content")), 300).trim();
            String skillRaw = safe(m.get("skill")).trim();
            if (content.isBlank() && skillRaw.isBlank()) continue;

            String reqType = "NICE".equalsIgnoreCase(safe(m.get("reqType"))) ? "NICE" : "MUST";
            String category = safe(m.get("category")).toUpperCase(Locale.ROOT);
            if (!CATEGORIES.contains(category)) category = "OTHER";

            Skill skill = skillNormalizer.match(skillRaw);
            if (skill == null && !content.isBlank()) {
                List<Skill> mentioned = skillNormalizer.mentioned(content);
                if (!mentioned.isEmpty()) skill = mentioned.get(0);
            }
            if (skill != null) category = "SKILL";
            if (content.isBlank()) content = skill.getName();
            if (content.length() > 300) content = content.substring(0, 300);

            double weight = 3.0;
            Object w = m.get("weight");
            if (w instanceof Number n) weight = n.doubleValue();
            else if (w != null) {
                try { weight = Double.parseDouble(String.valueOf(w)); } catch (Exception ignored) { }
            }
            weight = Math.max(0.5, Math.min(5.0, weight));

            String dedupeKey = reqType + "|" + (skill != null ? "S" + skill.getId() : "T" + content.toLowerCase(Locale.ROOT));
            if (!seen.add(dedupeKey)) continue;

            JobRequirement r = new JobRequirement();
            r.setJobId(jobId);
            r.setReqType(reqType);
            r.setCategory(category);
            r.setSkillId(skill == null ? null : skill.getId());
            r.setContent(content);
            r.setWeight(BigDecimal.valueOf(weight));
            r.setSortNo(rows.size() + 1);
            rows.add(r);
        }
        return rows;
    }

    @Transactional
    public Map<String, Object> saveRequirements(Long userId, Long jobId, Requests.RequirementsSave req) {
        mustOwn(userId, jobId);
        if (req.requirements() == null || req.requirements().isEmpty()) throw new BizException("至少保留一条岗位要求");
        List<JobRequirement> rows = new ArrayList<>();
        int idx = 1;
        for (Requests.RequirementInput in : req.requirements()) {
            if (in == null || in.content() == null || in.content().isBlank()) continue;
            String content = in.content().trim();
            if (content.length() > 300) content = content.substring(0, 300);
            String reqType = "NICE".equalsIgnoreCase(in.reqType()) ? "NICE" : "MUST";
            String category = in.category() == null ? "OTHER" : in.category().toUpperCase(Locale.ROOT);
            if (!CATEGORIES.contains(category)) category = "OTHER";
            Skill skill = skillNormalizer.match(in.skill());
            if (skill == null) {
                List<Skill> mentioned = skillNormalizer.mentioned(content);
                if (!mentioned.isEmpty()) skill = mentioned.get(0);
            }
            if (skill != null) category = "SKILL";
            double weight = in.weight() == null ? ("NICE".equals(reqType) ? 1.5 : 3.0) : in.weight();
            weight = Math.max(0.5, Math.min(5.0, weight));
            JobRequirement r = new JobRequirement();
            r.setJobId(jobId);
            r.setReqType(reqType);
            r.setCategory(category);
            r.setSkillId(skill == null ? null : skill.getId());
            r.setContent(content);
            r.setWeight(BigDecimal.valueOf(weight));
            r.setSortNo(idx++);
            rows.add(r);
        }
        if (rows.isEmpty()) throw new BizException("至少保留一条有效的岗位要求");
        replaceRequirements(jobId, rows);
        return detail(userId, jobId);
    }

    private void replaceRequirements(Long jobId, List<JobRequirement> rows) {
        requirementMapper.deleteByJob(jobId);
        requirementMapper.insertBatch(rows);
        jobMapper.updateHash(jobId, computeHash(jobId));
    }

    private String computeHash(Long jobId) {
        Job job = jobMapper.findById(jobId);
        List<JobRequirement> rows = new ArrayList<>(requirementMapper.listByJob(jobId));
        rows.sort(Comparator.comparing(r -> r.getId() == null ? 0L : r.getId()));
        StringBuilder sb = new StringBuilder(job == null ? "" : job.getJdRaw()).append("||");
        for (JobRequirement r : rows) {
            sb.append(r.getReqType()).append('|').append(r.getCategory()).append('|')
                    .append(r.getSkillId() == null ? "" : r.getSkillId()).append('|')
                    .append(r.getContent()).append('|').append(r.getWeight()).append(';');
        }
        return HashUtil.sha256(sb.toString());
    }

    public Map<String, Object> detail(Long userId, Long jobId) {
        Job job = mustOwn(userId, jobId);
        List<JobRequirement> reqs = requirementMapper.listByJob(jobId);
        Application app = applicationMapper.findByJobId(jobId);
        List<MatchAnalysis> analyses = matchMapper.listByJob(jobId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("job", job);
        out.put("requirements", reqs);
        out.put("application", app);
        out.put("analyses", analyses);
        return out;
    }

    public Map<String, Object> update(Long userId, Long jobId, Requests.JobUpdate req) {
        Job job = mustOwn(userId, jobId);
        if (req.company() != null) job.setCompany(limit(req.company().trim(), 120));
        if (req.jobTitle() != null) job.setJobTitle(limit(req.jobTitle().trim(), 120));
        if (req.city() != null) job.setCity(limit(req.city().trim(), 60));
        if (req.salaryMin() != null) job.setSalaryMin(req.salaryMin());
        if (req.salaryMax() != null) job.setSalaryMax(req.salaryMax());
        if (req.sourceUrl() != null) job.setSourceUrl(limit(req.sourceUrl().trim(), 600));
        validateSalary(job.getSalaryMin(), job.getSalaryMax());
        jobMapper.updateFields(job);
        return detail(userId, jobId);
    }

    public void delete(Long userId, Long jobId) {
        mustOwn(userId, jobId);
        jobMapper.delete(jobId);
    }

    public Job mustOwn(Long userId, Long jobId) {
        Job job = jobMapper.findById(jobId);
        if (job == null || !job.getUserId().equals(userId)) throw new BizException(404, "岗位不存在或无权访问");
        return job;
    }

    private String safe(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private void validateSalary(Integer min, Integer max) {
        if ((min != null && min < 0) || (max != null && max < 0)) throw new BizException("薪资不能为负数");
        if (min != null && max != null && min > max) throw new BizException("薪资下限不能高于上限");
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private Integer asInt(Object o) {
        if (o == null) return null;
        if (o instanceof Number n) return n.intValue();
        try { return (int) Double.parseDouble(String.valueOf(o)); } catch (Exception e) { return null; }
    }

    private String limit(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }
}
