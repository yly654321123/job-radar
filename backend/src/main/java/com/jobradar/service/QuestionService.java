package com.jobradar.service;

import com.jobradar.common.BizException;
import com.jobradar.mapper.JobMapper;
import com.jobradar.mapper.MatchMapper;
import com.jobradar.mapper.PrepQuestionMapper;
import com.jobradar.mapper.ResumeMapper;
import com.jobradar.model.Job;
import com.jobradar.model.MatchAnalysis;
import com.jobradar.model.MatchItem;
import com.jobradar.model.PrepQuestion;
import com.jobradar.model.Resume;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuestionService {
    private final PrepQuestionMapper questionMapper;
    private final JobMapper jobMapper;
    private final MatchMapper matchMapper;
    private final ResumeMapper resumeMapper;
    private final AiService aiService;
    private final RuleEngine ruleEngine;

    private static final Set<String> TYPES = Set.of("TECH", "BEHAVIOR", "PROJECT", "GAP");

    public List<PrepQuestion> list(Long userId, Long jobId) {
        mustOwnJob(userId, jobId);
        return questionMapper.listByJob(userId, jobId);
    }

    @Transactional
    public List<PrepQuestion> generate(Long userId, Long jobId) {
        Job job = mustOwnJob(userId, jobId);
        MatchAnalysis analysis = matchMapper.findLatestSuccessByJob(jobId);
        if (analysis == null) throw new BizException("请先完成一次匹配分析，再生成针对性面试题");
        Resume resume = resumeMapper.findById(analysis.getResumeId());
        if (resume == null) throw new BizException("分析关联的简历已不存在，请重新分析后再试");
        List<MatchItem> items = matchMapper.listItems(analysis.getId());

        List<PrepQuestion> questions = null;
        String source = "RULE";
        if (aiService.isAvailable()) {
            try {
                Map<String, Object> ai = aiService.generateQuestions(userId, job, items, resume.getRawText());
                questions = parseAiQuestions(ai);
                if (questions != null && questions.size() >= 3) source = "AI";
                else questions = null;
            } catch (Exception e) {
                log.warn("AI question generation failed, fallback to rule. {}", e.getMessage());
            }
        }
        if (questions == null) {
            questions = ruleEngine.generateQuestions(job, items);
        }
        for (PrepQuestion q : questions) {
            q.setAnalysisId(analysis.getId());
            q.setJobId(jobId);
            q.setUserId(userId);
            q.setSource(source);
            q.setMasteryStatus("NEW");
        }
        questionMapper.deleteByJob(jobId, userId);
        if (!questions.isEmpty()) questionMapper.insertBatch(questions);
        return questionMapper.listByJob(userId, jobId);
    }

    public void updateMastery(Long userId, Long id, String status) {
        PrepQuestion q = mustOwnQuestion(userId, id);
        String s = status == null ? "" : status.toUpperCase(Locale.ROOT);
        if (!Set.of("NEW", "READY", "WEAK").contains(s)) throw new BizException("无效的掌握状态");
        questionMapper.updateMastery(q.getId(), s);
    }

    public void delete(Long userId, Long id) {
        PrepQuestion q = mustOwnQuestion(userId, id);
        questionMapper.delete(q.getId());
    }

    private PrepQuestion mustOwnQuestion(Long userId, Long id) {
        PrepQuestion q = questionMapper.findById(id);
        if (q == null || !q.getUserId().equals(userId)) throw new BizException(404, "题目不存在或无权访问");
        return q;
    }

    private Job mustOwnJob(Long userId, Long jobId) {
        Job job = jobMapper.findById(jobId);
        if (job == null || !job.getUserId().equals(userId)) throw new BizException(404, "岗位不存在或无权访问");
        return job;
    }

    private List<PrepQuestion> parseAiQuestions(Map<String, Object> ai) {
        if (ai == null) return null;
        Object raw = ai.get("questions");
        if (!(raw instanceof List<?> list) || list.isEmpty()) return null;
        List<PrepQuestion> out = new ArrayList<>();
        for (Object o : list) {
            if (out.size() >= 10) break;
            if (!(o instanceof Map<?, ?> m)) continue;
            String question = str(m.get("question"));
            if (question.isBlank()) continue;
            String type = str(m.get("type")).toUpperCase(Locale.ROOT);
            if (!TYPES.contains(type)) type = "TECH";
            PrepQuestion q = new PrepQuestion();
            q.setType(type);
            q.setQuestion(limit(question, 500));
            q.setAnswerOutline(limit(str(m.get("answerOutline")), 3000));
            out.add(q);
        }
        return out;
    }

    private String str(Object o) {
        if (o == null) return "";
        if (o instanceof List<?> l) {
            StringBuilder sb = new StringBuilder();
            for (Object x : l) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(x == null ? "" : String.valueOf(x).trim());
            }
            return sb.toString().trim();
        }
        return String.valueOf(o).trim();
    }

    private String limit(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }
}
