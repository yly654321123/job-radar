package com.jobradar.mapper;

import com.jobradar.model.Interview;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface InterviewMapper {
    @Insert("insert into interview(application_id, user_id, round_no, interview_time, format, notes, result) " +
            "values(#{applicationId}, #{userId}, #{roundNo}, #{interviewTime}, #{format}, #{notes}, #{result})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Interview interview);

    @Select("select i.*, j.company, j.job_title, a.stage, a.job_id as job_id from interview i " +
            "join application a on a.id=i.application_id join job j on j.id=a.job_id " +
            "where i.user_id=#{userId} order by i.interview_time asc, i.id asc")
    List<Interview> listByUser(Long userId);

    @Select("select * from interview where application_id=#{applicationId} order by interview_time asc, id asc")
    List<Interview> listByApplication(Long applicationId);

    @Select("select count(1) from interview where application_id=#{applicationId} and round_no=#{roundNo}")
    int countByApplicationAndRound(Long applicationId, Integer roundNo);

    @Select("select * from interview where id=#{id}")
    Interview findById(Long id);

    @Update("update interview set round_no=#{roundNo}, interview_time=#{interviewTime}, format=#{format}, notes=#{notes}, result=#{result} where id=#{id}")
    int update(Interview interview);

    @Delete("delete from interview where id=#{id}")
    int delete(Long id);
}
