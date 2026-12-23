package com.jobradar.mapper;

import com.jobradar.model.Skill;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SkillMapper {
    @Select("select * from skill order by category, id")
    List<Skill> listAll();
}
