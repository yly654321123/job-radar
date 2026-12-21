package com.jobradar.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class Requests {
    public record Register(@NotBlank(message = "请输入用户名") String username,
                           @NotBlank(message = "请输入密码") String password,
                           String nickname) {}

    public record Login(@NotBlank(message = "请输入用户名") String username,
                        @NotBlank(message = "请输入密码") String password) {}

    /** 期望薪资用字符串传参：不传(null)=保持原值，传空串=清空，传数字字符串=更新 */
    public record Profile(String nickname, String email, String targetRole, String targetCity,
                          String expectedSalaryMin, String expectedSalaryMax) {}

    public record ResumeText(@NotBlank(message = "请填写简历标题") String title,
                             @NotBlank(message = "请粘贴简历文本") @Size(min = 20, max = 20000, message = "简历文本长度需在 20-20000 字之间") String rawText) {}

    public record SkillItem(String name, String evidence) {}

    public record ResumeVersion(String title, String summary, String education, String experiences,
                                String projects, String rawText, List<SkillItem> skills) {}

    public record JobCreate(String company, String jobTitle, String city, Integer salaryMin, Integer salaryMax,
                            String sourceUrl,
                            @NotBlank(message = "请粘贴岗位 JD") @Size(min = 20, max = 30000, message = "JD 文本长度需在 20-30000 字之间") String jdRaw) {}

    public record JobUpdate(String company, String jobTitle, String city, Integer salaryMin, Integer salaryMax, String sourceUrl) {}

    public record RequirementInput(String reqType, String category, String skill, String content, Double weight) {}

    public record RequirementsSave(List<RequirementInput> requirements) {}

    public record AnalyzeRequest(Long resumeId) {}

    public record StageChange(@NotBlank(message = "缺少目标阶段") String stage, String note, String closedReason) {}

    public record ApplicationUpdate(Long resumeId, LocalDateTime nextActionAt, Boolean clearNextAction,
                                    String nextActionNote, String closedReason) {}

    public record InterviewInput(Integer roundNo, @NotNull(message = "请选择面试时间") LocalDateTime interviewTime,
                                 String format, String notes, String result) {}

    public record QuestionUpdate(@NotBlank String masteryStatus) {}

    public record SkillInput(@NotBlank(message = "技能名称不能为空") String name, String aliases, String category) {}
}
