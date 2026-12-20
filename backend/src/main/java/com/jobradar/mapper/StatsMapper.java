package com.jobradar.mapper;

import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

public interface StatsMapper {
    List<Map<String, Object>> currentStageCounts(@Param("userId") Long userId);

    List<Map<String, Object>> reachedCounts(@Param("userId") Long userId);

    List<Map<String, Object>> eventTrend(@Param("userId") Long userId, @Param("days") int days);

    List<Map<String, Object>> followUps(@Param("userId") Long userId);

    List<Map<String, Object>> highMatchUnapplied(@Param("userId") Long userId);

    List<Map<String, Object>> topGaps(@Param("userId") Long userId);

    List<Map<String, Object>> scoreBuckets(@Param("userId") Long userId);

    Map<String, Object> totals(@Param("userId") Long userId);

    Integer weeklyApplied(@Param("userId") Long userId);
}
