package com.jobradar.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.common.BizException;
import com.jobradar.common.HashUtil;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.ResumeMapper;
import com.jobradar.mapper.ResumeSkillMapper;
import com.jobradar.model.Resume;
import com.jobradar.model.ResumeSkill;
import com.jobradar.model.Skill;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResumeService {
    private final ResumeMapper resumeMapper;
    private final ResumeSkillMapper resumeSkillMapper;
    private final SkillNormalizer skillNormalizer;
    private final RuleEngine ruleEngine;
    private final AiService aiService;
    private final ObjectMapper objectMapper;

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    public List<Map<String, Object>> list(Long userId) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Resume r : resumeMapper.listByUser(userId)) {
            Map<String, Object> m = baseMap(r);
            m.remove("rawText");
            out.add(m);
        }
        return out;
    }

    public Map<String, Object> detail(Long userId, Long id) {
        return baseMap(mustOwn(userId, id));
    }

    @Transactional
    public Map<String, Object> createFromText(Long userId, Requests.ResumeText req) {
        return baseMap(createRecord(userId, req.title().trim(), req.rawText().trim(), null, null, null));
    }

    @Transactional
    public Map<String, Object> upload(Long userId, MultipartFile file, String title) {
        if (file == null || file.isEmpty()) throw new BizException("请选择 PDF 文件");
        String name = file.getOriginalFilename() == null ? "resume.pdf" : file.getOriginalFilename();
        if (!name.toLowerCase().endsWith(".pdf")) throw new BizException("仅支持上传 PDF 文件，或改用粘贴文本");
        String text;
        try {
            text = extractPdfText(file.getBytes());
        } catch (Exception e) {
            throw new BizException("PDF 解析失败，请确认文件未损坏，或改用粘贴文本");
        }
        if (text == null || text.trim().length() < 20) {
            throw new BizException("未能从 PDF 中提取到文字（可能是扫描件），请改用粘贴文本");
        }
        if (text.length() > 20000) text = text.substring(0, 20000);
        String orgName = name;
        String path = "";
        try {
            Path dir = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(dir);
            String stored = UUID.randomUUID() + ".pdf";
            Path target = dir.resolve(stored);
            Files.copy(file.getInputStream(), target);
            path = target.toString();
        } catch (Exception e) {
            log.warn("Save upload file failed: {}", e.getMessage());
        }
        String finalTitle = title == null || title.isBlank() ? name.replaceAll("(?i)\\.pdf$", "") : title.trim();
        Resume r = createRecord(userId, finalTitle, text.trim(), orgName, path, null);
        return baseMap(r);
    }

    private String extractPdfText(byte[] bytes) throws Exception {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            if (doc.getNumberOfPages() > 20) {
                PDFTextStripper stripper = new PDFTextStripper();
                stripper.setEndPage(20);
                return stripper.getText(doc);
            }
            return new PDFTextStripper().getText(doc);
        }
    }

    private Resume createRecord(Long userId, String title, String rawText, String orgName, String filePath, Integer isDefault) {
        List<Resume> existing = resumeMapper.listByUser(userId);
        Resume r = new Resume();
        r.setUserId(userId);
        r.setTitle(limit(title == null ? "" : title, 120));
        r.setVersionNo(1);
        r.setIsDefault(isDefault != null ? isDefault : (existing.isEmpty() ? 1 : 0));
        r.setOriginalFileName(limit(orgName == null ? "" : orgName, 255));
        r.setFilePath(limit(filePath == null ? "" : filePath, 500));
        r.setRawText(rawText);
        r.setParsedJson("{}");
        r.setContentHash(HashUtil.sha256(rawText));
        r.setParseStatus("PENDING");
        resumeMapper.insert(r);
        parseAndSave(r);
        return resumeMapper.findById(r.getId());
    }

    private void parseAndSave(Resume resume) {
        String raw = resume.getRawText();
        Map<String, Object> parsed = null;
        String source = "RULE";
        if (aiService.isAvailable()) {
            try {
                Map<String, Object> ai = aiService.parseResume(resume.getUserId(), raw);
                parsed = normalizeParsed(ai, raw);
                if (parsed != null) source = "AI";
            } catch (Exception e) {
                log.warn("AI resume parse failed, fallback to rule. {}", e.getMessage());
            }
        }
        if (parsed == null) {
            parsed = ruleEngine.parseResume(raw);
        }
        try {
            String json = objectMapper.writeValueAsString(parsed);
            resumeMapper.updateParsed(resume.getId(), json, HashUtil.sha256(raw), "PARSED");
            syncSkills(resume.getId(), parsed.get("skills"), source);
        } catch (Exception e) {
            log.error("Save parsed resume failed", e);
            resumeMapper.updateParsed(resume.getId(), "{}", HashUtil.sha256(raw), "FAILED");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> normalizeParsed(Map<String, Object> ai, String rawText) {
        if (ai == null) return null;
        boolean looksValid = ai.containsKey("skills") || ai.containsKey("summary") || ai.containsKey("education") || ai.containsKey("projects");
        if (!looksValid) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", str(ai.get("summary")));
        out.put("education", str(ai.get("education")));
        out.put("experiences", str(ai.get("experiences")));
        out.put("projects", str(ai.get("projects")));
        List<Map<String, Object>> skills = new ArrayList<>();
        Object rawSkills = ai.get("skills");
        if (rawSkills instanceof List<?> list) {
            for (Object o : list) {
                if (skills.size() >= 20) break;
                if (o instanceof Map<?, ?> m) {
                    String name = str(m.get("name"));
                    if (name.isBlank()) continue;
                    Map<String, Object> sm = new LinkedHashMap<>();
                    sm.put("name", limit(name, 80));
                    sm.put("evidence", limit(str(m.get("evidence")), 400));
                    skills.add(sm);
                }
            }
        }
        if (skills.isEmpty()) {
            Object ruleSkills = ruleEngine.parseResume(rawText).get("skills");
            if (ruleSkills instanceof List<?> list) {
                for (Object o : list) {
                    if (o instanceof Map<?, ?> m) {
                        Map<String, Object> sm = new LinkedHashMap<>();
                        sm.put("name", str(m.get("name")));
                        sm.put("evidence", str(m.get("evidence")));
                        skills.add(sm);
                    }
                }
            }
        }
        out.put("skills", skills);
        return out;
    }

    @Transactional
    public Map<String, Object> saveAsNewVersion(Long userId, Long sourceId, Requests.ResumeVersion req) {
        Resume src = mustOwn(userId, sourceId);
        String rawText = req.rawText() == null || req.rawText().isBlank() ? src.getRawText() : req.rawText().trim();
        if (rawText.length() > 20000) rawText = rawText.substring(0, 20000);

        Map<String, Object> parsed = new LinkedHashMap<>();
        parsed.put("summary", str(req.summary()));
        parsed.put("education", str(req.education()));
        parsed.put("experiences", str(req.experiences()));
        parsed.put("projects", str(req.projects()));
        List<Map<String, Object>> skills = new ArrayList<>();
        if (req.skills() != null) {
            for (Requests.SkillItem si : req.skills()) {
                if (si == null || si.name() == null || si.name().isBlank()) continue;
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("name", si.name().trim());
                sm.put("evidence", si.evidence() == null ? "" : si.evidence().trim());
                skills.add(sm);
            }
        }
        if (skills.isEmpty()) {
            List<Map<String, Object>> extracted = new ArrayList<>();
            for (SkillNormalizer.Extracted e : skillNormalizer.extractFromText(rawText)) {
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("name", e.skill().getName());
                sm.put("evidence", e.evidence());
                extracted.add(sm);
            }
            skills = extracted;
        }
        parsed.put("skills", skills);

        Resume r = new Resume();
        r.setUserId(userId);
        r.setTitle(limit(req.title() == null || req.title().isBlank() ? src.getTitle() : req.title().trim(), 120));
        int maxVersion = 0;
        for (Resume item : resumeMapper.listByUser(userId)) {
            if (item.getVersionNo() != null && item.getVersionNo() > maxVersion) maxVersion = item.getVersionNo();
        }
        r.setVersionNo(maxVersion + 1);
        r.setIsDefault(0);
        r.setOriginalFileName(src.getOriginalFileName());
        r.setFilePath(src.getFilePath());
        r.setRawText(rawText);
        r.setContentHash(HashUtil.sha256(rawText));
        r.setParseStatus("PARSED");
        try {
            r.setParsedJson(objectMapper.writeValueAsString(parsed));
        } catch (Exception e) {
            r.setParsedJson("{}");
        }
        resumeMapper.insert(r);
        syncSkills(r.getId(), skills, "MANUAL");
        return baseMap(resumeMapper.findById(r.getId()));
    }

    @Transactional
    public void setDefault(Long userId, Long id) {
        mustOwn(userId, id);
        resumeMapper.clearDefault(userId);
        resumeMapper.setDefault(id);
    }

    @Transactional
    public void delete(Long userId, Long id) {
        Resume r = mustOwn(userId, id);
        resumeMapper.delete(id);
        if (r.getIsDefault() != null && r.getIsDefault() == 1) {
            List<Resume> left = resumeMapper.listByUser(userId);
            if (!left.isEmpty()) {
                resumeMapper.clearDefault(userId);
                resumeMapper.setDefault(left.get(0).getId());
            }
        }
    }

    public Resume getDefaultOrThrow(Long userId) {
        Resume r = resumeMapper.findDefault(userId);
        if (r == null) r = resumeMapper.findLatest(userId);
        if (r == null) throw new BizException("还没有简历，请先到「简历库」添加一份简历");
        return r;
    }

    public Resume mustOwn(Long userId, Long id) {
        Resume r = resumeMapper.findById(id);
        if (r == null || !r.getUserId().equals(userId)) throw new BizException(404, "简历不存在或无权访问");
        return r;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> baseMap(Resume r) {
        Map<String, Object> m = objectMapper.convertValue(r, new TypeReference<LinkedHashMap<String, Object>>() {});
        Map<String, Object> parsed = new LinkedHashMap<>();
        try {
            if (r.getParsedJson() != null && !r.getParsedJson().isBlank()) {
                parsed = objectMapper.readValue(r.getParsedJson(), new TypeReference<LinkedHashMap<String, Object>>() {});
            }
        } catch (Exception ignored) {
        }
        m.remove("parsedJson");
        m.put("parsed", parsed);
        m.put("skills", resumeSkillMapper.listByResume(r.getId()));
        return m;
    }

    private void syncSkills(Long resumeId, Object skillsObj, String source) {
        resumeSkillMapper.deleteByResume(resumeId);
        if (!(skillsObj instanceof List<?> list) || list.isEmpty()) return;
        List<ResumeSkill> rows = new ArrayList<>();
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m)) continue;
            String name = str(m.get("name"));
            if (name.isBlank()) continue;
            if (rows.size() >= 24) break;
            ResumeSkill rs = new ResumeSkill();
            rs.setResumeId(resumeId);
            Skill skill = skillNormalizer.match(name);
            rs.setSkillId(skill == null ? null : skill.getId());
            rs.setRawName(limit(name, 80));
            rs.setEvidenceText(limit(str(m.get("evidence")), 500));
            rs.setSource(source);
            rows.add(rs);
        }
        if (!rows.isEmpty()) resumeSkillMapper.insertBatch(rows);
    }

    private String str(Object o) {
        return o == null ? "" : String.valueOf(o).trim();
    }

    private String limit(String s, int max) {
        if (s == null) return "";
        return s.length() > max ? s.substring(0, max) : s;
    }
}
