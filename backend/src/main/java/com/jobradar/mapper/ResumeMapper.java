package com.jobradar.mapper;

import com.jobradar.model.Resume;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ResumeMapper {
    @Select("select * from resume where user_id=#{userId} order by is_default desc, id desc")
    List<Resume> listByUser(Long userId);

    @Select("select * from resume where id=#{id}")
    Resume findById(Long id);

    @Select("select * from resume where user_id=#{userId} and is_default=1 order by id desc limit 1")
    Resume findDefault(Long userId);

    @Select("select * from resume where user_id=#{userId} order by id desc limit 1")
    Resume findLatest(Long userId);

    @Insert("insert into resume(user_id, title, version_no, is_default, original_file_name, file_path, raw_text, parsed_json, content_hash, parse_status) " +
            "values(#{userId}, #{title}, #{versionNo}, #{isDefault}, #{originalFileName}, #{filePath}, #{rawText}, #{parsedJson}, #{contentHash}, #{parseStatus})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Resume resume);

    @Update("update resume set parsed_json=#{parsedJson}, content_hash=#{contentHash}, parse_status=#{parseStatus} where id=#{id}")
    int updateParsed(@Param("id") Long id, @Param("parsedJson") String parsedJson,
                     @Param("contentHash") String contentHash, @Param("parseStatus") String parseStatus);

    @Update("update resume set original_file_name=#{originalFileName}, file_path=#{filePath} where id=#{id}")
    int updateFile(@Param("id") Long id, @Param("originalFileName") String originalFileName, @Param("filePath") String filePath);

    @Update("update resume set is_default=0 where user_id=#{userId}")
    int clearDefault(Long userId);

    @Update("update resume set is_default=1 where id=#{id}")
    int setDefault(Long id);

    @Delete("delete from resume where id=#{id}")
    int delete(Long id);
}
