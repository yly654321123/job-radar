package com.jobradar.mapper;

import com.jobradar.model.User;
import org.apache.ibatis.annotations.*;

@Mapper
public interface UserMapper {
    @Select("select * from sys_user where username = #{username}")
    User findByUsername(String username);

    @Select("select * from sys_user where id = #{id}")
    User findById(Long id);

    @Insert("insert into sys_user(username, password_hash, nickname, email, role, target_role, target_city, expected_salary_min, expected_salary_max) " +
            "values(#{username}, #{passwordHash}, #{nickname}, #{email}, #{role}, #{targetRole}, #{targetCity}, #{expectedSalaryMin}, #{expectedSalaryMax})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Update("update sys_user set nickname=#{nickname}, email=#{email}, target_role=#{targetRole}, target_city=#{targetCity}, " +
            "expected_salary_min=#{expectedSalaryMin}, expected_salary_max=#{expectedSalaryMax} where id=#{id}")
    int updateProfile(User user);
}
