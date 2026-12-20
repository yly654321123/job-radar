package com.jobradar.mapper;

import com.jobradar.model.ResumeSkill;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ResumeSkillMapper {
    @Select("select rs.*, s.name as skill_name from resume_skill rs left join skill s on s.id = rs.skill_id where rs.resume_id=#{resumeId} order by rs.id")
    List<ResumeSkill> listByResume(Long resumeId);

    @Delete("delete from resume_skill where resume_id=#{resumeId}")
    int deleteByResume(Long resumeId);

    @Insert("<script>insert into resume_skill(resume_id, skill_id, raw_name, evidence_text, source) values " +
            "<foreach collection='list' item='it' separator=','>(#{it.resumeId}, #{it.skillId}, #{it.rawName}, #{it.evidenceText}, #{it.source})</foreach></script>")
    int insertBatch(List<ResumeSkill> list);
}
