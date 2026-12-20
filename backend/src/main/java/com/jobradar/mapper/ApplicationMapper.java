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

    int updateEditable(Application application);

    int insertEvent(ApplicationEvent event);

    List<ApplicationEvent> listEvents(Long applicationId);
}
