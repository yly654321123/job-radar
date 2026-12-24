package com.jobradar.service;

import com.jobradar.common.BizException;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.ApplicationMapper;
import com.jobradar.mapper.InterviewMapper;
import com.jobradar.mapper.JobMapper;
import com.jobradar.mapper.MatchMapper;
import com.jobradar.mapper.ResumeMapper;
import com.jobradar.model.Application;
import com.jobradar.model.ApplicationEvent;
import com.jobradar.model.Interview;
import com.jobradar.model.MatchAnalysis;
import com.jobradar.model.Resume;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ApplicationService {
    private final ApplicationMapper applicationMapper;
    private final InterviewMapper interviewMapper;
    private final JobMapper jobMapper;
    private final ResumeMapper resumeMapper;
    private final MatchMapper matchMapper;

    public static final List<String> PIPELINE = List.of("TO_APPLY", "APPLIED", "WRITTEN_TEST", "INTERVIEW", "OFFER");
    public static final Set<String> TERMINAL = Set.of("REJECTED", "WITHDRAWN");

    public List<Application> kanban(Long userId) {
        return applicationMapper.listKanban(userId);
    }

    public Map<String, Object> detail(Long userId, Long appId) {
        Application app = mustOwn(userId, appId);
        List<ApplicationEvent> events = applicationMapper.listEvents(appId);
        List<Interview> interviews = interviewMapper.listByApplication(appId);
        MatchAnalysis latest = matchMapper.findLatestSuccessByJob(app.getJobId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("application", app);
        out.put("events", events);
        out.put("interviews", interviews);
        out.put("latestAnalysis", latest);
        return out;
    }

    @Transactional
    public Map<String, Object> changeStage(Long userId, Long appId, Requests.StageChange req) {
        Application app = mustOwn(userId, appId);
        String from = app.getStage();
        String to = req.stage() == null ? "" : req.stage().trim().toUpperCase(Locale.ROOT);
        if (!PIPELINE.contains(to) && !TERMINAL.contains(to)) throw new BizException("未知的投递阶段");
        if (to.equals(from)) return detail(userId, appId);

        int fi = PIPELINE.indexOf(from);
        int ti = PIPELINE.indexOf(to);
        boolean allowed = false;
        if (fi >= 0 && ti >= 0 && ti > fi) allowed = true;          // 向前推进（可跨阶段）
        if (fi < 0 && ti == 0) allowed = true;                      // 已结束 → 重新开始
        if (fi >= 0 && TERMINAL.contains(to)) allowed = true;       // 进行中 → 未通过/放弃
        if (!allowed) throw new BizException("不能从「" + label(from) + "」直接流转到「" + label(to) + "」");

        LocalDateTime appliedAt = app.getAppliedAt();
        if (appliedAt == null && ti >= 1) appliedAt = LocalDateTime.now();
        String closedReason = TERMINAL.contains(to) ? trim(req.closedReason()) : "";
        if (closedReason.length() > 280) closedReason = closedReason.substring(0, 280);
        int updated = applicationMapper.updateStageIfCurrent(appId, from, to, appliedAt, closedReason);
        if (updated != 1) throw new BizException("投递状态已被其他操作更新，请刷新后重试");

        String note = trim(req.note());
        if (note.isBlank()) {
            if (TERMINAL.contains(to)) {
                note = ("REJECTED".equals(to) ? "标记为未通过" : "标记为已放弃") + (closedReason.isBlank() ? "" : "：" + closedReason);
            } else {
                note = "状态变更为「" + label(to) + "」";
            }
        }
        if (note.length() > 450) note = note.substring(0, 450);
        ApplicationEvent ev = new ApplicationEvent();
        ev.setApplicationId(appId);
        ev.setFromStage(from);
        ev.setToStage(to);
        ev.setNote(note);
        applicationMapper.insertEvent(ev);
        return detail(userId, appId);
    }

    public Map<String, Object> update(Long userId, Long appId, Requests.ApplicationUpdate req) {
        Application app = mustOwn(userId, appId);
        if (req.resumeId() != null) {
            Resume r = resumeMapper.findById(req.resumeId());
            if (r == null || !r.getUserId().equals(userId)) throw new BizException("所选简历不存在");
            app.setResumeId(req.resumeId());
        }
        if (req.nextActionAt() != null) app.setNextActionAt(req.nextActionAt());
        else if (Boolean.TRUE.equals(req.clearNextAction())) app.setNextActionAt(null);
        if (req.nextActionNote() != null) {
            String n = req.nextActionNote().trim();
            app.setNextActionNote(n.length() > 250 ? n.substring(0, 250) : n);
        }
        if (req.closedReason() != null) {
            String n = req.closedReason().trim();
            app.setClosedReason(n.length() > 280 ? n.substring(0, 280) : n);
        }
        applicationMapper.updateEditable(app);
        return detail(userId, appId);
    }

    @Transactional
    public synchronized Map<String, Object> addInterview(Long userId, Long appId, Requests.InterviewInput req) {
        Application app = mustOwn(userId, appId);
        int round = req.roundNo() != null && req.roundNo() > 0 ? req.roundNo() : interviewMapper.listByApplication(appId).size() + 1;
        if (interviewMapper.countByApplicationAndRound(appId, round) > 0) {
            throw new BizException("该投递的第 " + round + " 轮面试已存在，请直接编辑已有日程");
        }
        Interview it = new Interview();
        it.setApplicationId(appId);
        it.setUserId(userId);
        it.setRoundNo(round);
        it.setInterviewTime(req.interviewTime());
        it.setFormat(req.format() == null || req.format().isBlank() ? "视频面试" : req.format().trim());
        it.setNotes(req.notes() == null ? "" : req.notes().trim());
        it.setResult("PENDING");
        interviewMapper.insert(it);

        // 若还在更早阶段，自动推进到「面试」，并写入事件日志
        int fi = PIPELINE.indexOf(app.getStage());
        if (fi >= 0 && fi < PIPELINE.indexOf("INTERVIEW")) {
            String from = app.getStage();
            LocalDateTime appliedAt = app.getAppliedAt() == null ? LocalDateTime.now() : app.getAppliedAt();
            int updated = applicationMapper.updateStageIfCurrent(appId, from, "INTERVIEW", appliedAt, "");
            if (updated != 1) throw new BizException("投递状态已被其他操作更新，请刷新后重试");
            ApplicationEvent ev = new ApplicationEvent();
            ev.setApplicationId(appId);
            ev.setFromStage(from);
            ev.setToStage("INTERVIEW");
            ev.setNote("添加面试日程，自动进入面试阶段");
            applicationMapper.insertEvent(ev);
        }
        return detail(userId, appId);
    }

    public Interview updateInterview(Long userId, Long id, Requests.InterviewInput req) {
        Interview it = mustOwnInterview(userId, id);
        if (req.roundNo() != null && req.roundNo() > 0 && !req.roundNo().equals(it.getRoundNo())) {
            if (interviewMapper.countByApplicationAndRound(it.getApplicationId(), req.roundNo()) > 0) {
                throw new BizException("该投递的第 " + req.roundNo() + " 轮面试已存在");
            }
            it.setRoundNo(req.roundNo());
        }
        if (req.interviewTime() != null) it.setInterviewTime(req.interviewTime());
        if (req.format() != null && !req.format().isBlank()) it.setFormat(req.format().trim());
        if (req.notes() != null) it.setNotes(req.notes().trim());
        if (req.result() != null && !req.result().isBlank()) {
            String r = req.result().toUpperCase(Locale.ROOT);
            if (!Set.of("PENDING", "PASSED", "FAILED").contains(r)) throw new BizException("无效的面试结果");
            it.setResult(r);
        }
        interviewMapper.update(it);
        return interviewMapper.findById(id);
    }

    public void deleteInterview(Long userId, Long id) {
        mustOwnInterview(userId, id);
        interviewMapper.delete(id);
    }

    public List<Interview> listInterviews(Long userId) {
        return interviewMapper.listByUser(userId);
    }

    public Application mustOwn(Long userId, Long appId) {
        Application app = applicationMapper.findById(appId);
        if (app == null || !app.getUserId().equals(userId)) throw new BizException(404, "投递记录不存在或无权访问");
        return app;
    }

    private Interview mustOwnInterview(Long userId, Long id) {
        Interview it = interviewMapper.findById(id);
        if (it == null || !it.getUserId().equals(userId)) throw new BizException(404, "面试记录不存在或无权访问");
        return it;
    }

    public static String label(String stage) {
        if (stage == null) return "";
        return switch (stage) {
            case "TO_APPLY" -> "待投递";
            case "APPLIED" -> "已投递";
            case "WRITTEN_TEST" -> "笔试";
            case "INTERVIEW" -> "面试";
            case "OFFER" -> "Offer";
            case "REJECTED" -> "未通过";
            case "WITHDRAWN" -> "已放弃";
            default -> stage;
        };
    }

    private String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
