package com.jobradar.mapper;

import com.jobradar.model.Application;
import com.jobradar.model.ApplicationEvent;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ApplicationMapper {
    int insert(Application application);

    Application findById(Long id);

    Application findByJobId(Long jobId);

    List<Application> listKanban(@Param("userId") Long userId);

    int updateStage(@Param("id") Long id, @Param("stage") String stage,
                    @Param("appliedAt") LocalDateTime appliedAt, @Param("closedReason") String closedReason);

    /** 乐观并发：仅当当前阶段仍等于 expectedStage 时才更新，避免并发流转写入重复事件。 */
    int updateStageIfCurrent(@Param("id") Long id, @Param("expectedStage") String expectedStage,
                             @Param("stage") String stage, @Param("appliedAt") LocalDateTime appliedAt,
                             @Param("closedReason") String closedReason);

    int updateEditable(Application application);

    int insertEvent(ApplicationEvent event);

    List<ApplicationEvent> listEvents(Long applicationId);
}
