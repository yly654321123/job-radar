package com.jobradar.mapper;

import com.jobradar.model.MatchAnalysis;
import com.jobradar.model.MatchItem;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MatchMapper {

    @Insert("insert into match_analysis(user_id, job_id, resume_id, status, prompt_version, jd_hash, resume_hash, model, engine) " +
            "values(#{userId}, #{jobId}, #{resumeId}, #{status}, #{promptVersion}, #{jdHash}, #{resumeHash}, #{model}, #{engine})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertAnalysis(MatchAnalysis analysis);

    @Select("select * from match_analysis where id=#{id}")
    MatchAnalysis findById(Long id);

    @Select("select ma.*, j.company, j.job_title, r.title as resume_title from match_analysis ma " +
            "join job j on j.id=ma.job_id left join resume r on r.id=ma.resume_id where ma.id=#{id}")
    MatchAnalysis findDetailById(Long id);

    @Select("select * from match_analysis where job_id=#{jobId} and resume_id=#{resumeId} and jd_hash=#{jdHash} " +
            "and resume_hash=#{resumeHash} and prompt_version=#{promptVersion} and status='SUCCESS' order by id desc limit 1")
    MatchAnalysis findCache(@Param("jobId") Long jobId, @Param("resumeId") Long resumeId, @Param("jdHash") String jdHash,
                            @Param("resumeHash") String resumeHash, @Param("promptVersion") String promptVersion);

    @Select("select * from match_analysis where job_id=#{jobId} and resume_id=#{resumeId} and status='PROCESSING' order by id desc limit 1")
    MatchAnalysis findProcessing(@Param("jobId") Long jobId, @Param("resumeId") Long resumeId);

    @Select("select * from match_analysis where job_id=#{jobId} order by id desc limit 20")
    List<MatchAnalysis> listByJob(Long jobId);

    @Select("select * from match_analysis where job_id=#{jobId} and status='SUCCESS' order by id desc limit 1")
    MatchAnalysis findLatestSuccessByJob(Long jobId);

    @Update("update match_analysis set status=#{status}, total_score=#{totalScore}, dimension_json=#{dimensionJson}, " +
            "engine=#{engine}, model=#{model}, error_msg=#{errorMsg}, finished_at=#{finishedAt} where id=#{id}")
    int updateResult(@Param("id") Long id, @Param("status") String status, @Param("totalScore") BigDecimal totalScore,
                     @Param("dimensionJson") String dimensionJson, @Param("engine") String engine,
                     @Param("model") String model, @Param("errorMsg") String errorMsg,
                     @Param("finishedAt") LocalDateTime finishedAt);

    @Insert("<script>insert into match_item(analysis_id, requirement_id, match_level, evidence_quote, evidence_verified, gap_advice, weight, req_type, req_content, req_category) values " +
            "<foreach collection='list' item='it' separator=','>(#{it.analysisId}, #{it.requirementId}, #{it.matchLevel}, #{it.evidenceQuote}, #{it.evidenceVerified}, #{it.gapAdvice}, #{it.weight}, #{it.reqType}, #{it.reqContent}, #{it.reqCategory})</foreach></script>")
    int insertItems(List<MatchItem> items);

    @Select("select mi.*, s.name as skill_name from match_item mi " +
            "left join job_requirement jr on jr.id = mi.requirement_id " +
            "left join skill s on s.id = jr.skill_id " +
            "where mi.analysis_id = #{analysisId} order by field(mi.req_type,'MUST','NICE'), mi.id")
    List<MatchItem> listItems(Long analysisId);

    @Delete("delete from match_item where analysis_id=#{analysisId}")
    int deleteItems(Long analysisId);
}
