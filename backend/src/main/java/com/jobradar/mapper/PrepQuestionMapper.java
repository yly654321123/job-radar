package com.jobradar.mapper;

import com.jobradar.model.PrepQuestion;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface PrepQuestionMapper {
    @Insert("<script>insert into prep_question(analysis_id, job_id, user_id, type, question, answer_outline, source, mastery_status) values " +
            "<foreach collection='list' item='it' separator=','>(#{it.analysisId}, #{it.jobId}, #{it.userId}, #{it.type}, #{it.question}, #{it.answerOutline}, #{it.source}, #{it.masteryStatus})</foreach></script>")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertBatch(List<PrepQuestion> list);

    @Select("select * from prep_question where job_id=#{jobId} and user_id=#{userId} order by field(type,'GAP','TECH','PROJECT','BEHAVIOR'), id")
    List<PrepQuestion> listByJob(@Param("userId") Long userId, @Param("jobId") Long jobId);

    @Select("select * from prep_question where id=#{id}")
    PrepQuestion findById(Long id);

    @Update("update prep_question set mastery_status=#{masteryStatus} where id=#{id}")
    int updateMastery(@Param("id") Long id, @Param("masteryStatus") String masteryStatus);

    @Delete("delete from prep_question where id=#{id}")
    int delete(Long id);

    @Delete("delete from prep_question where job_id=#{jobId} and user_id=#{userId}")
    int deleteByJob(@Param("jobId") Long jobId, @Param("userId") Long userId);
}
