package com.jobradar.service;

import com.jobradar.mapper.InterviewMapper;
import com.jobradar.mapper.StatsMapper;
import com.jobradar.model.Interview;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DashboardServiceTest {

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("工作台只统计未完成且未开始的面试，数量在截断前计算")
    void workbenchCountsPendingFutureInterviewsBeforeTruncating() {
        StatsMapper statsMapper = mock(StatsMapper.class);
        InterviewMapper interviewMapper = mock(InterviewMapper.class);
        DashboardService service = new DashboardService(statsMapper, interviewMapper);

        LocalDateTime now = LocalDateTime.now();
        List<Interview> all = new ArrayList<>();
        for (int i = 1; i <= 5; i++) all.add(interview(now.plusDays(i), "PENDING"));
        all.add(interview(now.plusDays(2), null));
        all.add(interview(now.plusDays(1), "PASSED"));
        all.add(interview(now.plusDays(1), "FAILED"));
        all.add(interview(now.minusDays(1), "PENDING"));
        when(interviewMapper.listByUser(1L)).thenReturn(all);

        when(statsMapper.currentStageCounts(1L)).thenReturn(List.of(
                row("APPLIED", 2L), row("INTERVIEW", 1L), row("OFFER", 1L), row("REJECTED", 5L)));
        when(statsMapper.followUps(1L)).thenReturn(List.of());
        when(statsMapper.reachedCounts(1L)).thenReturn(List.of());
        when(statsMapper.weeklyApplied(1L)).thenReturn(3);
        when(statsMapper.highMatchUnapplied(1L)).thenReturn(List.of());

        Map<String, Object> out = service.workbench(1L);

        Map<String, Object> stats = (Map<String, Object>) out.get("stats");
        assertEquals(6, stats.get("upcomingInterviews"));
        assertEquals(4L, stats.get("activeApplications"));
        assertEquals(1L, stats.get("offers"));
        assertEquals(3, stats.get("weeklyApplied"));

        List<Interview> upcoming = (List<Interview>) out.get("upcomingInterviews");
        assertEquals(4, upcoming.size());
        for (Interview it : upcoming) {
            assertTrue(it.getInterviewTime().isAfter(now));
            assertTrue(it.getResult() == null || "PENDING".equals(it.getResult()));
        }
        assertEquals(all.size(), out.get("allInterviewsCount"));
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("数据复盘：过长的缺口名称缩成短标签，完整要求保留在 detail 中")
    void insightsShortensLongGapLabels() {
        StatsMapper statsMapper = mock(StatsMapper.class);
        InterviewMapper interviewMapper = mock(InterviewMapper.class);
        DashboardService service = new DashboardService(statsMapper, interviewMapper);

        when(statsMapper.reachedCounts(1L)).thenReturn(List.of(row("TO_APPLY", 2L), row("APPLIED", 1L)));
        when(statsMapper.eventTrend(1L, 13)).thenReturn(List.of());
        String full = "自动化测试程序开发：负责编写自动化测试脚本或辅助工具（基于Python/Shell/C/C++）";
        Map<String, Object> longGap = new LinkedHashMap<>();
        longGap.put("name", full);
        longGap.put("cnt", 3);
        Map<String, Object> shortGap = new LinkedHashMap<>();
        shortGap.put("name", "项目管理");
        shortGap.put("cnt", 2);
        when(statsMapper.topGaps(1L)).thenReturn(List.of(longGap, shortGap));
        when(statsMapper.scoreBuckets(1L)).thenReturn(List.of());
        when(statsMapper.currentStageCounts(1L)).thenReturn(List.of());
        when(statsMapper.totals(1L)).thenReturn(Map.<String, Object>of("analyses", 2L, "jobs", 2L));

        Map<String, Object> out = service.insights(1L);

        List<Map<String, Object>> gaps = (List<Map<String, Object>>) out.get("topGaps");
        assertEquals("自动化测试程序开发", gaps.get(0).get("name"));
        assertEquals(full, gaps.get(0).get("detail"));
        assertEquals(3L, gaps.get(0).get("count"));
        assertEquals("项目管理", gaps.get(1).get("name"));
        assertEquals("项目管理", gaps.get(1).get("detail"));
        List<Map<String, Object>> funnel = (List<Map<String, Object>>) out.get("funnel");
        assertEquals(2L, funnel.get(0).get("count"));
    }

    private Interview interview(LocalDateTime time, String result) {
        Interview it = new Interview();
        it.setInterviewTime(time);
        it.setResult(result);
        return it;
    }

    private Map<String, Object> row(String stage, long cnt) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stage", stage);
        m.put("cnt", cnt);
        return m;
    }
}
