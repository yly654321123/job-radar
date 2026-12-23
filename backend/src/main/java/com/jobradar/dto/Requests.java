package com.jobradar.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class Requests {
    public record Register(@NotBlank(message = "请输入用户名") @Size(max = 50) String username,
                           @NotBlank(message = "请输入密码") @Size(max = 100) String password,
                           @Size(max = 50, message = "昵称不能超过 50 字") String nickname) {}

    public record Login(@NotBlank(message = "请输入用户名") String username,
                        @NotBlank(message = "请输入密码") String password) {}

    /** 期望薪资用字符串传参：不传(null)=保持原值，传空串=清空，传数字字符串=更新 */
    public record Profile(@Size(max = 50, message = "昵称不能超过 50 字") String nickname,
                          @Size(max = 100, message = "邮箱不能超过 100 字") String email,
                          @Size(max = 100, message = "目标岗位不能超过 100 字") String targetRole,
                          @Size(max = 60, message = "目标城市不能超过 60 字") String targetCity,
                          String expectedSalaryMin, String expectedSalaryMax) {}

    public record ResumeText(@NotBlank(message = "请填写简历标题") @Size(max = 120, message = "简历标题不能超过 120 字") String title,
                             @NotBlank(message = "请粘贴简历文本") @Size(min = 20, max = 20000, message = "简历文本长度需在 20-20000 字之间") String rawText) {}

    public record SkillItem(@Size(max = 80) String name, @Size(max = 600) String evidence) {}

    public record ResumeVersion(@Size(max = 120, message = "简历标题不能超过 120 字") String title,
                                String summary, String education, String experiences,
                                String projects, String rawText, List<SkillItem> skills) {}

    public record JobCreate(@Size(max = 120, message = "公司名称不能超过 120 字") String company,
                            @Size(max = 120, message = "岗位名称不能超过 120 字") String jobTitle,
                            @Size(max = 60, message = "城市名称不能超过 60 字") String city,
                            Integer salaryMin, Integer salaryMax,
                            @Size(max = 600, message = "来源链接不能超过 600 字") String sourceUrl,
                            @NotBlank(message = "请粘贴岗位 JD") @Size(min = 20, max = 30000, message = "JD 文本长度需在 20-30000 字之间") String jdRaw) {}

    public record JobUpdate(@Size(max = 120, message = "公司名称不能超过 120 字") String company,
                            @Size(max = 120, message = "岗位名称不能超过 120 字") String jobTitle,
                            @Size(max = 60, message = "城市名称不能超过 60 字") String city,
                            Integer salaryMin, Integer salaryMax,
                            @Size(max = 600, message = "来源链接不能超过 600 字") String sourceUrl) {}

    public record RequirementInput(String reqType, @Size(max = 20) String category,
                                   @Size(max = 80) String skill,
                                   @Size(max = 500, message = "要求内容不能超过 500 字") String content,
                                   Double weight) {}

    public record RequirementsSave(List<RequirementInput> requirements) {}

    public record AnalyzeRequest(Long resumeId) {}

    public record StageChange(@NotBlank(message = "缺少目标阶段") @Size(max = 20) String stage,
                              @Size(max = 500, message = "备注不能超过 500 字") String note,
                              @Size(max = 300, message = "结束原因不能超过 300 字") String closedReason) {}

    public record ApplicationUpdate(Long resumeId, LocalDateTime nextActionAt, Boolean clearNextAction,
                                    @Size(max = 300, message = "下一步说明不能超过 300 字") String nextActionNote,
                                    @Size(max = 300, message = "结束原因不能超过 300 字") String closedReason) {}

    public record InterviewInput(@Min(value = 1, message = "面试轮次至少为 1") @Max(99) Integer roundNo,
                                 @NotNull(message = "请选择面试时间") LocalDateTime interviewTime,
                                 @Size(max = 30, message = "面试形式不能超过 30 字") String format,
                                 String notes,
                                 @Size(max = 20) String result) {}

    public record QuestionUpdate(@NotBlank(message = "请选择掌握程度") @Size(max = 20) String masteryStatus) {}

    public record SkillInput(@NotBlank(message = "技能名称不能为空") @Size(max = 80) String name,
                             @Size(max = 500) String aliases,
                             @Size(max = 50) String category) {}
}
