package com.jobradar.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.ResumeMapper;
import com.jobradar.mapper.ResumeSkillMapper;
import com.jobradar.model.Resume;
import com.jobradar.model.ResumeSkill;
import com.jobradar.model.Skill;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ResumeServiceTest {

    private ResumeMapper resumeMapper;
    private ResumeSkillMapper resumeSkillMapper;
    private SkillNormalizer skillNormalizer;
    private ResumeService resumeService;
    private Map<Long, Resume> store;

    @BeforeEach
    void setUp() {
        resumeMapper = mock(ResumeMapper.class);
        resumeSkillMapper = mock(ResumeSkillMapper.class);
        skillNormalizer = mock(SkillNormalizer.class);
        resumeService = new ResumeService(resumeMapper, resumeSkillMapper, skillNormalizer,
                mock(RuleEngine.class), mock(AiService.class), new ObjectMapper());

        store = new HashMap<>();
        when(resumeMapper.findById(anyLong())).thenAnswer(inv -> store.get(inv.getArgument(0, Long.class)));
        when(resumeMapper.insert(any(Resume.class))).thenAnswer(inv -> {
            Resume r = inv.getArgument(0);
            r.setId(100L);
            store.put(100L, r);
            return 1;
        });
        when(resumeSkillMapper.listByResume(100L)).thenReturn(List.of());
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("另存为新版本：版本号取当前最大值+1，且不抢占默认简历")
    void saveAsNewVersionUsesMaxVersionAndIsNotDefault() {
        Resume src = resume(5L, 1, 1, "后端简历", "熟悉 Java 与 MySQL，做过订单系统。");
        Resume v1 = resume(1L, 1, 0, "后端简历", "早期版本");
        Resume v3 = resume(3L, 3, 0, "后端简历 v3", "第三个版本");
        store.put(5L, src);
        when(resumeMapper.listByUser(1L)).thenReturn(List.of(v1, v3, src));
        when(skillNormalizer.extractFromText(anyString())).thenReturn(List.of());

        Requests.ResumeVersion req = new Requests.ResumeVersion("后端简历 v4", "概述", "本科", "实习经历", "项目经历", null,
                List.of(new Requests.SkillItem("Java", "负责订单系统开发")));
        Map<String, Object> out = resumeService.saveAsNewVersion(1L, 5L, req);

        Resume saved = store.get(100L);
        assertNotNull(saved);
        assertEquals(4, saved.getVersionNo());
        assertEquals(0, saved.getIsDefault());
        assertEquals("后端简历 v4", saved.getTitle());
        assertEquals(src.getRawText(), saved.getRawText());
        assertTrue(saved.getParsedJson().contains("负责订单系统开发"));
        assertEquals(4, out.get("versionNo"));

        ArgumentCaptor<List<ResumeSkill>> cap = ArgumentCaptor.forClass(List.class);
        verify(resumeSkillMapper).deleteByResume(100L);
        verify(resumeSkillMapper).insertBatch(cap.capture());
        assertEquals(1, cap.getValue().size());
        ResumeSkill row = cap.getValue().get(0);
        assertEquals("Java", row.getRawName());
        assertEquals("负责订单系统开发", row.getEvidenceText());
        assertEquals("MANUAL", row.getSource());
    }

    @SuppressWarnings("unchecked")
    @Test
    @DisplayName("另存为新版本：未手填技能时从简历原文自动抽取")
    void saveAsNewVersionExtractsSkillsWhenNotProvided() {
        Resume src = resume(5L, 1, 1, "后端简历", "项目经历：使用 Java 开发订单系统。");
        store.put(5L, src);
        when(resumeMapper.listByUser(1L)).thenReturn(List.of(src));

        Skill java = new Skill();
        java.setId(7L);
        java.setName("Java");
        java.setAliases("Java,JavaSE");
        when(skillNormalizer.extractFromText(anyString()))
                .thenReturn(List.of(new SkillNormalizer.Extracted(java, "Java", "使用 Java 开发订单系统", 5)));
        when(skillNormalizer.match("Java")).thenReturn(java);

        resumeService.saveAsNewVersion(1L, 5L,
                new Requests.ResumeVersion(null, "概述", null, null, null, null, null));

        Resume saved = store.get(100L);
        assertEquals(2, saved.getVersionNo());
        assertEquals("后端简历", saved.getTitle());

        ArgumentCaptor<List<ResumeSkill>> cap = ArgumentCaptor.forClass(List.class);
        verify(resumeSkillMapper).insertBatch(cap.capture());
        ResumeSkill row = cap.getValue().get(0);
        assertEquals(7L, row.getSkillId());
        assertEquals("Java", row.getRawName());
        assertEquals("使用 Java 开发订单系统", row.getEvidenceText());
    }

    @Test
    @DisplayName("删除默认简历后，自动把剩余简历中的一份设为默认")
    void deleteDefaultResumePromotesAnother() {
        Resume def = resume(5L, 2, 1, "默认简历", "默认内容");
        Resume other = resume(6L, 1, 0, "旧简历", "旧内容");
        store.put(5L, def);
        store.put(6L, other);
        when(resumeMapper.listByUser(1L)).thenReturn(List.of(other));

        resumeService.delete(1L, 5L);

        verify(resumeMapper).delete(5L);
        verify(resumeMapper).clearDefault(1L);
        verify(resumeMapper).setDefault(6L);
    }

    private Resume resume(long id, int versionNo, int isDefault, String title, String rawText) {
        Resume r = new Resume();
        r.setId(id);
        r.setUserId(1L);
        r.setTitle(title);
        r.setVersionNo(versionNo);
        r.setIsDefault(isDefault);
        r.setRawText(rawText);
        r.setOriginalFileName("");
        r.setFilePath("");
        return r;
    }
}
