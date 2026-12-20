package com.jobradar.mapper;

import com.jobradar.model.JobRequirement;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface JobRequirementMapper {
    @Select("select jr.*, s.name as skill_name from job_requirement jr left join skill s on s.id = jr.skill_id " +
            "where jr.job_id=#{jobId} order by field(jr.req_type,'MUST','NICE'), jr.sort_no, jr.id")
    List<JobRequirement> listByJob(Long jobId);

    @Delete("delete from job_requirement where job_id=#{jobId}")
    int deleteByJob(Long jobId);

    @Insert("<script>insert into job_requirement(job_id, req_type, category, skill_id, content, weight, sort_no) values " +
            "<foreach collection='list' item='it' separator=','>(#{it.jobId}, #{it.reqType}, #{it.category}, #{it.skillId}, #{it.content}, #{it.weight}, #{it.sortNo})</foreach></script>")
    int insertBatch(List<JobRequirement> list);
}
