package com.jobradar.service;

import com.jobradar.mapper.SkillMapper;
import com.jobradar.model.Skill;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 技能词典归一化与文本证据定位。AI 与规则引擎共用同一套标准技能表。
 */
@Component
@RequiredArgsConstructor
public class SkillNormalizer {
    private final SkillMapper skillMapper;

    public record Extracted(Skill skill, String alias, String evidence, int position) {}

    public List<Skill> allSkills() {
        return skillMapper.listAll();
    }

    public Skill match(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        for (Skill s : allSkills()) {
            if (s.getName().equalsIgnoreCase(key)) return s;
            for (String a : aliasesOf(s)) {
                if (a.equalsIgnoreCase(key)) return s;
            }
        }
        return null;
    }

    public List<String> aliasesOf(Skill s) {
        Set<String> set = new LinkedHashSet<>();
        set.add(s.getName());
        if (s.getAliases() != null) {
            for (String a : s.getAliases().split("[,，]")) {
                if (!a.isBlank()) set.add(a.trim());
            }
        }
        return new ArrayList<>(set);
    }

    private boolean asciiAlnum(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    public Pattern patternFor(Skill s) {
        String regex = aliasesOf(s).stream()
                .sorted((a, b) -> b.length() - a.length())
                .map(a -> {
                    String pre = asciiAlnum(a.charAt(0)) ? "(?<![A-Za-z0-9_])" : "";
                    String post = "(?![A-Za-z0-9_])";
                    return pre + Pattern.quote(a) + post;
                })
                .collect(Collectors.joining("|"));
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    public String findMatchedAlias(String text, Skill s) {
        if (text == null || text.isBlank()) return null;
        Matcher m = patternFor(s).matcher(text);
        return m.find() ? m.group() : null;
    }

    public boolean mentions(String text, Skill s) {
        return findMatchedAlias(text, s) != null;
    }

    /** 返回文本中提到的标准技能（按词典顺序去重） */
    public List<Skill> mentioned(String text) {
        List<Skill> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        for (Skill s : allSkills()) {
            if (mentions(text, s)) out.add(s);
        }
        return out;
    }

    /** 从简历原文中截取包含该技能的直接证据句（保证是原文子串） */
    public String evidenceFor(String text, Skill s) {
        if (text == null || text.isBlank()) return "";
        Pattern p = patternFor(s);
        for (String seg : text.split("[。\\n\\r；;！!？?]+")) {
            String t = seg.trim();
            if (t.length() < 2 || isHeaderSegment(t)) continue;
            if (p.matcher(t).find()) {
                return t.length() > 280 ? t.substring(0, 280) : t;
            }
        }
        Matcher m = p.matcher(text);
        if (m.find()) {
            int start = Math.max(0, m.start() - 40);
            int end = Math.min(text.length(), m.start() + 120);
            return text.substring(start, end).replaceAll("\\s+", " ").trim();
        }
        return "";
    }

    /** 姓名/求职意向这类抬头行虽然可能带技能词，但不算经历证据。 */
    private boolean isHeaderSegment(String t) {
        return t.contains("|") || t.contains("｜")
                || (t.length() <= 24 && (t.contains("求职意向") || t.contains("应聘") || t.contains("简历")));
    }

    public List<Extracted> extractFromText(String text) {
        List<Extracted> list = new ArrayList<>();
        if (text == null || text.isBlank()) return list;
        for (Skill s : allSkills()) {
            Matcher m = patternFor(s).matcher(text);
            if (m.find()) {
                list.add(new Extracted(s, m.group(), evidenceFor(text, s), m.start()));
            }
        }
        list.sort((a, b) -> Integer.compare(a.position(), b.position()));
        return list.size() > 18 ? new ArrayList<>(list.subList(0, 18)) : list;
    }
}
