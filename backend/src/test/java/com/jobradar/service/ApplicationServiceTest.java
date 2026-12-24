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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApplicationServiceTest {

    private ApplicationMapper applicationMapper;
    private InterviewMapper interviewMapper;
    private MatchMapper matchMapper;
    private ApplicationService service;
    private Application app;

    @BeforeEach
    void setUp() {
        applicationMapper = mock(ApplicationMapper.class);
        interviewMapper = mock(InterviewMapper.class);
        JobMapper jobMapper = mock(JobMapper.class);
        ResumeMapper resumeMapper = mock(ResumeMapper.class);
        matchMapper = mock(MatchMapper.class);
        service = new ApplicationService(applicationMapper, interviewMapper, jobMapper, resumeMapper, matchMapper);

        app = new Application();
        app.setId(10L);
        app.setUserId(1L);
        app.setJobId(2L);
        app.setStage("APPLIED");
        app.setAppliedAt(LocalDateTime.of(2026, 12, 1, 9, 0));
        app.setClosedReason("");
        when(applicationMapper.findById(10L)).thenReturn(app);
        when(applicationMapper.updateStageIfCurrent(anyLong(), anyString(), anyString(), any(), anyString()))
                .thenReturn(1);
        when(applicationMapper.listEvents(10L)).thenReturn(List.of());
        when(interviewMapper.listByApplication(10L)).thenReturn(List.of());
        when(matchMapper.findLatestSuccessByJob(2L)).thenReturn(null);
    }

    @Test
    @DisplayName("阶段可以向前推进，并写入一条流转日志")
    void forwardTransitionUpdatesStageAndWritesEvent() {
        service.changeStage(1L, 10L, new Requests.StageChange("interview", "", ""));

        verify(applicationMapper).updateStageIfCurrent(10L, "APPLIED", "INTERVIEW", app.getAppliedAt(), "");
        ArgumentCaptor<ApplicationEvent> cap = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(applicationMapper).insertEvent(cap.capture());
        ApplicationEvent ev = cap.getValue();
        assertEquals("APPLIED", ev.getFromStage());
        assertEquals("INTERVIEW", ev.getToStage());
        assertTrue(ev.getNote().contains("面试"));
    }

    @Test
    @DisplayName("阶段不能回退到更早的进行中阶段")
    void backwardTransitionIsRejected() {
        BizException ex = assertThrows(BizException.class,
                () -> service.changeStage(1L, 10L, new Requests.StageChange("TO_APPLY", null, null)));

        assertTrue(ex.getMessage().contains("不能从"));
        verify(applicationMapper, never()).updateStageIfCurrent(anyLong(), anyString(), anyString(), any(), anyString());
        verify(applicationMapper, never()).insertEvent(any());
    }

    @Test
    @DisplayName("标记未通过时记录结束原因，过长会截断到 280 字")
    void terminalStageStoresTrimmedReason() {
        String reason = "  岗".repeat(200);
        service.changeStage(1L, 10L, new Requests.StageChange("REJECTED", null, reason));

        String expected = reason.trim();
        expected = expected.length() > 280 ? expected.substring(0, 280) : expected;
        verify(applicationMapper).updateStageIfCurrent(10L, "APPLIED", "REJECTED", app.getAppliedAt(), expected);

        ArgumentCaptor<ApplicationEvent> cap = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(applicationMapper).insertEvent(cap.capture());
        assertEquals("REJECTED", cap.getValue().getToStage());
        assertTrue(cap.getValue().getNote().startsWith("标记为未通过：岗"));
    }

    @Test
    @DisplayName("已结束的投递允许重新回到待投递")
    void terminalCanRestartFromToApply() {
        app.setStage("REJECTED");
        app.setClosedReason("岗位已关闭");

        service.changeStage(1L, 10L, new Requests.StageChange("TO_APPLY", "重新考虑这家公司", null));

        verify(applicationMapper).updateStageIfCurrent(10L, "REJECTED", "TO_APPLY", app.getAppliedAt(), "");
        ArgumentCaptor<ApplicationEvent> cap = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(applicationMapper).insertEvent(cap.capture());
        assertEquals("REJECTED", cap.getValue().getFromStage());
        assertEquals("TO_APPLY", cap.getValue().getToStage());
        assertEquals("重新考虑这家公司", cap.getValue().getNote());
    }

    @Test
    @DisplayName("并发流转冲突时拒绝更新且不写重复事件")
    void concurrentStageChangeIsRejected() {
        when(applicationMapper.updateStageIfCurrent(anyLong(), anyString(), anyString(), any(), anyString()))
                .thenReturn(0);

        BizException ex = assertThrows(BizException.class,
                () -> service.changeStage(1L, 10L, new Requests.StageChange("INTERVIEW", "", "")));
        assertTrue(ex.getMessage().contains("已被其他操作更新"));
        verify(applicationMapper, never()).insertEvent(any());
    }

    @Test
    @DisplayName("在更早阶段添加面试日程时，自动推进到面试阶段并记录事件")
    void addInterviewAutoAdvancesToInterviewStage() {
        app.setStage("TO_APPLY");
        app.setAppliedAt(null);
        LocalDateTime time = LocalDateTime.of(2026, 12, 25, 14, 0);

        service.addInterview(1L, 10L, new Requests.InterviewInput(null, time, null, "准备项目介绍", null));

        ArgumentCaptor<Interview> ic = ArgumentCaptor.forClass(Interview.class);
        verify(interviewMapper).insert(ic.capture());
        Interview saved = ic.getValue();
        assertEquals(1, saved.getRoundNo());
        assertEquals(time, saved.getInterviewTime());
        assertEquals("视频面试", saved.getFormat());
        assertEquals("PENDING", saved.getResult());
        assertTrue(saved.getNotes().contains("准备项目介绍"));

        verify(applicationMapper).updateStageIfCurrent(eq(10L), eq("TO_APPLY"), eq("INTERVIEW"),
                any(LocalDateTime.class), eq(""));
        ArgumentCaptor<ApplicationEvent> ec = ArgumentCaptor.forClass(ApplicationEvent.class);
        verify(applicationMapper).insertEvent(ec.capture());
        assertEquals("TO_APPLY", ec.getValue().getFromStage());
        assertEquals("INTERVIEW", ec.getValue().getToStage());
    }

    @Test
    @DisplayName("同一投递重复预约同一轮面试会被拒绝")
    void addInterviewRejectsDuplicateRound() {
        when(interviewMapper.countByApplicationAndRound(10L, 2)).thenReturn(1);
        BizException ex = assertThrows(BizException.class, () -> service.addInterview(1L, 10L,
                new Requests.InterviewInput(2, LocalDateTime.of(2026, 12, 25, 14, 0), null, "", null)));
        assertTrue(ex.getMessage().contains("已存在"));
        verify(interviewMapper, never()).insert(any());
    }

    @Test
    @DisplayName("添加面试时若阶段已被其他操作更新，则拒绝且不写事件")
    void addInterviewRejectsStaleStage() {
        app.setStage("TO_APPLY");
        when(applicationMapper.updateStageIfCurrent(anyLong(), anyString(), anyString(), any(), anyString()))
                .thenReturn(0);
        BizException ex = assertThrows(BizException.class, () -> service.addInterview(1L, 10L,
                new Requests.InterviewInput(null, LocalDateTime.of(2026, 12, 25, 14, 0), null, "", null)));
        assertTrue(ex.getMessage().contains("已被其他操作更新"));
        verify(applicationMapper, never()).insertEvent(any());
    }

    @Test
    @DisplayName("已到 Offer 阶段再添加面试，不会改动当前阶段")
    void addInterviewDoesNotRegressFromOffer() {
        app.setStage("OFFER");
        service.addInterview(1L, 10L,
                new Requests.InterviewInput(2, LocalDateTime.of(2026, 12, 26, 10, 0), "电话面试", "", null));

        ArgumentCaptor<Interview> ic = ArgumentCaptor.forClass(Interview.class);
        verify(interviewMapper).insert(ic.capture());
        assertEquals(2, ic.getValue().getRoundNo());
        verify(applicationMapper, never()).updateStageIfCurrent(anyLong(), anyString(), anyString(), any(), anyString());
        verify(applicationMapper, never()).insertEvent(any());
    }
}
