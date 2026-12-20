package com.jobradar.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.mapper.AiLogMapper;
import com.jobradar.model.AiCallLog;
import com.jobradar.model.Job;
import com.jobradar.model.JobRequirement;
import com.jobradar.model.MatchItem;
import com.jobradar.model.Resume;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容的大模型客户端。所有场景统一走 callJson，并将耗时、Token、成功与否写入 ai_call_log。
 * AI 失败时由上层降级到 RuleEngine，不影响主流程。
 */
@Service
public class AiService {
    private final ObjectMapper objectMapper;
    private final AiLogMapper aiLogMapper;
    private final boolean enabled;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int timeoutSeconds;
    private final String promptVersion;
    private final HttpClient httpClient;

    public AiService(ObjectMapper objectMapper, AiLogMapper aiLogMapper,
                     @Value("${ai.enabled:false}") boolean enabled,
                     @Value("${ai.base-url:https://api.deepseek.com}") String baseUrl,
                     @Value("${ai.api-key:}") String apiKey,
                     @Value("${ai.model:deepseek-chat}") String model,
                     @Value("${ai.timeout-seconds:45}") int timeoutSeconds,
                     @Value("${ai.prompt-version:v1}") String promptVersion) {
        this.objectMapper = objectMapper;
        this.aiLogMapper = aiLogMapper;
        this.enabled = enabled;
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.timeoutSeconds = timeoutSeconds;
        this.promptVersion = promptVersion;
        this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public boolean isAvailable() {
        return enabled && apiKey != null && !apiKey.isBlank() && baseUrl != null && !baseUrl.isBlank();
    }

    public String model() {
        return model;
    }

    public String promptVersion() {
        return promptVersion;
    }

    // ------------------------------------------------------------------
    // 1. 简历结构化
    // ------------------------------------------------------------------
    public Map<String, Object> parseResume(Long userId, String rawText) {
        String system = """
                你是严谨的简历结构化助手。只输出一个 JSON 对象，不要输出 Markdown 代码块或任何解释。
                JSON 结构：
                {"summary":"不超过80字的候选人概述","education":"教育经历合并为一段纯文本，保留学校/专业/学历/时间段；没有则空字符串","experiences":"工作或实习经历合并为一段纯文本，保留公司/岗位/时间段/成果；没有则空字符串","projects":"项目经历合并为一段纯文本，保留项目名/技术栈/你的职责/量化成果；没有则空字符串","skills":[{"name":"标准技能名","evidence":"简历原文中支持该技能的句子（逐字摘抄）"}]}
                要求：skills 提取 4-15 个最相关的硬技能；evidence 必须是简历原文中的句子，禁止编造；保持信息真实，无法判断的内容留空；不要输出手机号、邮箱、身份证号等隐私信息。""";
        String safe = limit(maskPii(rawText), 7000);
        return callJson(userId, "RESUME_PARSE", system, "请解析以下简历：\n" + safe);
    }

    // ------------------------------------------------------------------
    // 2. JD 要求解析
    // ------------------------------------------------------------------
    public Map<String, Object> parseJob(Long userId, String rawText) {
        String system = """
                你是招聘 JD 解析助手。只输出一个 JSON 对象，不要输出 Markdown 代码块或任何解释。
                JSON 结构：
                {"company":"公司名，无法判断则空字符串","title":"岗位名，无法判断则空字符串","city":"城市，无法判断则空字符串","salaryMin":null,"salaryMax":null,"requirements":[{"reqType":"MUST 或 NICE","category":"SKILL/EXPERIENCE/EDUCATION/CERTIFICATE/SOFT/OTHER","skill":"标准技能名，非技能要求填空字符串","content":"要求原文的精简表述","weight":3}]}
                规则：
                1. 硬性要求 reqType=MUST，weight 为数字：核心技能 4-5，其他 2-4；加分/优先项 reqType=NICE，weight 1-2；
                2. 最多拆分 14 条，不要把同一句话拆成多条；只有明确出现“加分/优先/最好”等词才归为 NICE；
                3. category：技能类为 SKILL；学历/专业/毕业时间归 EDUCATION；工作年限/实习经历归 EXPERIENCE；证书/英语等级归 CERTIFICATE；沟通/团队/抗压等归 SOFT；其余 OTHER；
                4. skill 字段尽量归一为常见标准名称（如 Java、Spring Boot、Spring MVC、MyBatis、MySQL、Redis、Vue、JavaScript、Linux、Git、Docker、消息队列、多线程、JVM）；
                5. content 要保留原意，不超过 120 字。""";
        String safe = limit(maskPii(rawText), 6000);
        return callJson(userId, "JD_PARSE", system, "请解析以下招聘 JD：\n" + safe);
    }

    // ------------------------------------------------------------------
    // 3. 证据化匹配分析
    // ------------------------------------------------------------------
    public Map<String, Object> match(Long userId, Resume resume, List<JobRequirement> reqs) {
        String system = """
                你是严格且诚实的求职匹配分析助手。只输出一个 JSON 对象，不要输出 Markdown 代码块或任何解释。
                JSON 结构：
                {"items":[{"requirementId":123,"matchLevel":"MATCH/PARTIAL/GAP","evidenceQuote":"从简历原文逐字摘抄的支持证据，没有证据则空字符串","gapAdvice":"若为 PARTIAL 或 GAP，给出具体、可执行的补充建议；MATCH 则为空字符串"}]}
                判定标准：
                - MATCH：简历中有直接、明确的证据；
                - PARTIAL：简历中有相关但不充分或间接的证据；
                - GAP：简历中找不到任何证据。
                硬性要求：
                1. 严禁编造简历中没有的经历、技能或数字；
                2. evidenceQuote 必须与简历原文逐字一致（不能改写、不能拼接、不能概括），没有证据必须为空字符串；
                3. 每条要求都必须给出结果，requirementId 原样返回；
                4. gapAdvice 不超过 60 字，要具体可执行；MATCH 时为空字符串。""";
        StringBuilder sb = new StringBuilder();
        sb.append("【简历原文】\n").append(limit(maskPii(resume.getRawText()), 6500)).append("\n\n");
        sb.append("【岗位要求】\n");
        for (JobRequirement r : reqs) {
            String skill = r.getSkillName() == null ? "" : r.getSkillName();
            sb.append("[requirementId=").append(r.getId()).append("][").append(r.getReqType()).append("][")
                    .append(r.getCategory()).append("]")
                    .append(skill.isBlank() ? "" : "[技能:" + skill + "]")
                    .append(" ").append(r.getContent()).append("\n");
        }
        sb.append("\n请逐条判断并输出 JSON。");
        return callJson(userId, "MATCH", system, sb.toString());
    }

    // ------------------------------------------------------------------
    // 4. 面试题生成
    // ------------------------------------------------------------------
    public Map<String, Object> generateQuestions(Long userId, Job job, List<MatchItem> items, String resumeText) {
        String system = """
                你是面试辅导教练。只输出一个 JSON 对象，不要输出 Markdown 代码块或任何解释。
                JSON 结构：
                {"questions":[{"type":"TECH/BEHAVIOR/PROJECT/GAP","question":"面试题","answerOutline":"回答要点，3-5 条，结合候选人真实经历，不要编造不存在的经历"}]}
                要求：生成 6-8 道题；其中至少 2 道 GAP 类（针对匹配缺口，考察如何回应与补齐）、2 道 PROJECT 类（深挖简历项目）、1-2 道 TECH 类（考察岗位核心技能）、1 道 BEHAVIOR 类；
                题目要具体到岗位要求或简历细节，不要泛泛而谈；answerOutline 分点书写，使用 1. 2. 3. 编号。""";
        StringBuilder sb = new StringBuilder();
        sb.append("【目标岗位】").append(job.getCompany()).append(" - ").append(job.getJobTitle()).append("\n\n");
        sb.append("【要求与匹配结果】\n");
        for (MatchItem it : items) {
            sb.append("- [").append(it.getMatchLevel()).append("][").append(it.getReqType()).append("] ")
                    .append(it.getReqContent());
            if (it.getSkillName() != null && !it.getSkillName().isBlank()) sb.append("（技能：").append(it.getSkillName()).append("）");
            sb.append("\n");
        }
        sb.append("\n【简历原文（节选）】\n").append(limit(maskPii(resumeText), 2500));
        return callJson(userId, "QUESTIONS", system, sb.toString());
    }

    // ------------------------------------------------------------------
    // 统一调用
    // ------------------------------------------------------------------
    public Map<String, Object> callJson(Long userId, String scene, String systemPrompt, String userPrompt) {
        long start = System.currentTimeMillis();
        int promptTokens = 0;
        int completionTokens = 0;
        String error = null;
        Map<String, Object> parsed = null;
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("messages", List.of(
                    Map.of("role", "system", "content", systemPrompt),
                    Map.of("role", "user", "content", userPrompt)));
            body.put("temperature", 0.2);
            body.put("stream", false);
            String requestJson = objectMapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder(URI.create(endpoint()))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestJson, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() / 100 != 2) {
                throw new RuntimeException("AI 服务返回 HTTP " + response.statusCode() + "：" + limit(response.body(), 160));
            }
            JsonNode root = objectMapper.readTree(response.body());
            JsonNode usage = root.path("usage");
            promptTokens = usage.path("prompt_tokens").asInt(0);
            completionTokens = usage.path("completion_tokens").asInt(0);
            String content = root.path("choices").path(0).path("message").path("content").asText("");
            if (content.isBlank()) {
                throw new RuntimeException("AI 返回内容为空");
            }
            parsed = parseJsonObject(content);
            return parsed;
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new RuntimeException(friendlyError(error), e);
        } finally {
            try {
                AiCallLog log = new AiCallLog();
                log.setUserId(userId);
                log.setScene(scene);
                log.setModel(model);
                log.setPromptTokens(promptTokens);
                log.setCompletionTokens(completionTokens);
                log.setLatencyMs((int) (System.currentTimeMillis() - start));
                log.setSuccess(error == null && parsed != null ? 1 : 0);
                log.setErrorCode(error == null ? "" : limit(error, 280));
                aiLogMapper.insert(log);
            } catch (Exception ignored) {
                // 日志失败不影响主流程
            }
        }
    }

    private String endpoint() {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + "/chat/completions";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseJsonObject(String content) throws Exception {
        String text = content.trim();
        if (text.startsWith("```")) {
            text = text.replaceFirst("^```[a-zA-Z]*\\s*", "").replaceFirst("\\s*```$", "");
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start < 0 || end <= start) {
            throw new RuntimeException("AI 返回不是合法 JSON");
        }
        Map<String, Object> map = objectMapper.readValue(text.substring(start, end + 1), Map.class);
        if (map == null) throw new RuntimeException("AI 返回不是合法 JSON");
        return map;
    }

    private String friendlyError(String error) {
        String e = error == null ? "" : error;
        if (e.contains("timed out") || e.contains("timeout") || e.contains("Timeout")) return "AI 服务响应超时";
        if (e.contains("HTTP 401") || e.contains("HTTP 403")) return "AI 服务鉴权失败，请检查 API Key";
        if (e.contains("HTTP 429")) return "AI 服务请求过于频繁或额度不足";
        return limit(e, 140);
    }

    public String maskPii(String text) {
        if (text == null) return "";
        String s = text.replaceAll("1[3-9]\\d{9}", "[手机号已隐藏]");
        s = s.replaceAll("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[邮箱已隐藏]");
        s = s.replaceAll("\\d{17}[\\dXx]", "[证件号已隐藏]");
        return s;
    }

    private String limit(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }

    public List<String> emptyList() {
        return new ArrayList<>();
    }
}
