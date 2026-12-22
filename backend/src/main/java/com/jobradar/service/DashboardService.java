package com.jobradar.service;

import com.jobradar.mapper.InterviewMapper;
import com.jobradar.mapper.StatsMapper;
import com.jobradar.model.Interview;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DashboardService {
    private final StatsMapper statsMapper;
    private final InterviewMapper interviewMapper;

    public Map<String, Object> workbench(Long userId) {
        List<Interview> allInterviews = interviewMapper.listByUser(userId);
        LocalDateTime now = LocalDateTime.now();
        List<Interview> upcoming = new ArrayList<>();
        for (Interview it : allInterviews) {
            boolean pending = it.getResult() == null || "PENDING".equals(it.getResult());
            if (it.getInterviewTime() != null && pending && it.getInterviewTime().isAfter(now)) {
                upcoming.add(it);
            }
        }
        int upcomingCount = upcoming.size();
        if (upcoming.size() > 4) upcoming = new ArrayList<>(upcoming.subList(0, 4));

        Map<String, Long> stageCounts = toCountMap(statsMapper.currentStageCounts(userId));
        long active = 0;
        for (String s : ApplicationService.PIPELINE) active += stageCounts.getOrDefault(s, 0L);
        long offers = stageCounts.getOrDefault("OFFER", 0L);

        List<Map<String, Object>> followUps = new ArrayList<>();
        for (Map<String, Object> raw : statsMapper.followUps(userId)) {
            Map<String, Object> m = new LinkedHashMap<>(raw);
            LocalDateTime t = toDateTime(raw.get("nextActionAt"));
            m.put("nextActionAt", t);
            m.put("overdue", t != null && t.isBefore(now));
            followUps.add(m);
        }

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("activeApplications", active);
        stats.put("offers", offers);
        stats.put("upcomingInterviews", upcomingCount);
        Integer weekly = statsMapper.weeklyApplied(userId);
        stats.put("weeklyApplied", weekly == null ? 0 : weekly);
        stats.put("funnel", buildReachedFunnel(statsMapper.reachedCounts(userId)));

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("stats", stats);
        out.put("upcomingInterviews", upcoming);
        out.put("followUps", followUps);
        out.put("highMatch", statsMapper.highMatchUnapplied(userId));
        out.put("allInterviewsCount", allInterviews.size());
        return out;
    }

    public Map<String, Object> insights(Long userId) {
        List<Map<String, Object>> funnel = buildReachedFunnel(statsMapper.reachedCounts(userId));
        long base = 0;
        if (!funnel.isEmpty()) base = num(funnel.get(0).get("count"));
        for (Map<String, Object> row : funnel) {
            long c = num(row.get("count"));
            double rate = base > 0 ? Math.round(c * 1000.0 / base) / 10.0 : 0.0;
            row.put("rate", rate);
        }

        // 最近 14 天动态
        Map<String, Long> trendRaw = new LinkedHashMap<>();
        for (Map<String, Object> m : statsMapper.eventTrend(userId, 13)) {
            trendRaw.put(String.valueOf(m.get("day")), num(m.get("cnt")));
        }
        List<String> trendLabels = new ArrayList<>();
        List<Long> trendValues = new ArrayList<>();
        DateTimeFormatter df = DateTimeFormatter.ofPattern("MM-dd");
        for (int i = 13; i >= 0; i--) {
            LocalDate d = LocalDate.now().minusDays(i);
            trendLabels.add(d.format(df));
            trendValues.add(trendRaw.getOrDefault(d.toString(), 0L));
        }

        // 技能缺口 Top
        List<Map<String, Object>> topGaps = new ArrayList<>();
        for (Map<String, Object> m : statsMapper.topGaps(userId)) {
            String full = String.valueOf(m.get("name"));
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("name", gapLabel(full));
            row.put("detail", full);
            row.put("count", num(m.get("cnt")));
            topGaps.add(row);
        }

        // 匹配分分布
        long[] buckets = new long[5];
        for (Map<String, Object> m : statsMapper.scoreBuckets(userId)) {
            long b = num(m.get("bucket"));
            long c = num(m.get("cnt"));
            if (b < 60) buckets[0] += c;
            else if (b < 70) buckets[1] += c;
            else if (b < 80) buckets[2] += c;
            else if (b < 90) buckets[3] += c;
            else buckets[4] += c;
        }
        List<Map<String, Object>> scoreBuckets = new ArrayList<>();
        String[] labels = {"0-59", "60-69", "70-79", "80-89", "90-100"};
        for (int i = 0; i < labels.length; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("label", labels[i]);
            row.put("count", buckets[i]);
            scoreBuckets.add(row);
        }

        Map<String, Long> stageCounts = toCountMap(statsMapper.currentStageCounts(userId));
        List<Map<String, Object>> currentStages = new ArrayList<>();
        for (String s : ApplicationService.PIPELINE) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("stage", s);
            row.put("label", ApplicationService.label(s));
            row.put("count", stageCounts.getOrDefault(s, 0L));
            currentStages.add(row);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("funnel", funnel);
        out.put("trend", Map.of("labels", trendLabels, "values", trendValues));
        out.put("topGaps", topGaps);
        out.put("scoreBuckets", scoreBuckets);
        out.put("currentStages", currentStages);
        out.put("totals", statsMapper.totals(userId));
        return out;
    }

    /** 缺口图 Y 轴标签：整段要求文本太长时取冒号前的短标题或截断，完整内容放在 detail 里给悬浮提示。 */
    private String gapLabel(String name) {
        if (name == null) return "";
        String t = name.strip();
        if (t.length() <= 14) return t;
        int idx = t.indexOf('：');
        if (idx < 0) idx = t.indexOf(':');
        if (idx >= 2 && idx <= 14) return t.substring(0, idx).strip();
        return t.substring(0, 13) + "…";
    }

    private List<Map<String, Object>> buildReachedFunnel(List<Map<String, Object>> reached) {
        Map<String, Long> map = toCountMap(reached);
        List<Map<String, Object>> out = new ArrayList<>();
        for (String s : ApplicationService.PIPELINE) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("stage", s);
            row.put("label", ApplicationService.label(s));
            row.put("count", map.getOrDefault(s, 0L));
            out.add(row);
        }
        return out;
    }

    private Map<String, Long> toCountMap(List<Map<String, Object>> rows) {
        Map<String, Long> out = new LinkedHashMap<>();
        if (rows == null) return out;
        for (Map<String, Object> m : rows) {
            Object s = m.get("stage");
            if (s == null) continue;
            out.put(String.valueOf(s), num(m.get("cnt")));
        }
        return out;
    }

    private long num(Object o) {
        if (o == null) return 0;
        if (o instanceof Number n) return n.longValue();
        try { return Long.parseLong(String.valueOf(o)); } catch (Exception e) { return 0; }
    }

    private LocalDateTime toDateTime(Object o) {
        if (o == null) return null;
        if (o instanceof LocalDateTime l) return l;
        if (o instanceof Timestamp t) return t.toLocalDateTime();
        try { return LocalDateTime.parse(String.valueOf(o).replace(' ', 'T')); } catch (Exception e) { return null; }
    }
}
