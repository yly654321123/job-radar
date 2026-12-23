package com.jobradar.mapper;

import com.jobradar.model.Skill;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface SkillMapper {
    @Select("select * from skill order by category, id")
    List<Skill> listAll();

    @Select("<script>select * from skill <where><if test='q != null and q != \"\"'>name like concat('%', #{q}, '%') escape '!' or aliases like concat('%', #{q}, '%') escape '!'</if></where> order by category, id</script>")
    List<Skill> search(@Param("q") String q);

    @Select("select * from skill where id=#{id}")
    Skill findById(Long id);

    @Insert("insert into skill(name, aliases, category) values(#{name}, #{aliases}, #{category})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Skill skill);

    @Update("update skill set name=#{name}, aliases=#{aliases}, category=#{category} where id=#{id}")
    int update(Skill skill);

    @Delete("delete from skill where id=#{id}")
    int delete(Long id);
}
