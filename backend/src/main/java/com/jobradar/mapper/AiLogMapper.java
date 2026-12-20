package com.jobradar.mapper;

import com.jobradar.model.AiCallLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface AiLogMapper {
    @Insert("insert into ai_call_log(user_id, scene, model, prompt_tokens, completion_tokens, latency_ms, success, error_code) " +
            "values(#{userId}, #{scene}, #{model}, #{promptTokens}, #{completionTokens}, #{latencyMs}, #{success}, #{errorCode})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(AiCallLog log);

    @Select("select * from ai_call_log order by id desc limit #{limit}")
    List<AiCallLog> list(int limit);
}
