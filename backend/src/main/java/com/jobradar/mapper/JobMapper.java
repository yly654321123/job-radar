package com.jobradar.mapper;

import com.jobradar.model.Job;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface JobMapper {
    int insert(Job job);

    Job findById(Long id);

    List<Job> listByUser(@Param("userId") Long userId, @Param("q") String q, @Param("stage") String stage);

    int updateFields(Job job);

    int updateParseStatus(@Param("id") Long id, @Param("parseStatus") String parseStatus);

    int updateHash(@Param("id") Long id, @Param("jdHash") String jdHash);

    int delete(Long id);
}
