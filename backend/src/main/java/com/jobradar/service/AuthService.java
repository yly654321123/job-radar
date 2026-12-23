package com.jobradar.service;

import com.jobradar.common.BizException;
import com.jobradar.common.JwtUtil;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.UserMapper;
import com.jobradar.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    public Map<String, Object> register(Requests.Register req) {
        String username = req.username().trim();
        if (username.length() < 3 || username.length() > 20) throw new BizException("用户名长度需为 3-20 位");
        if (req.password().length() < 6) throw new BizException("密码至少 6 位");
        if (userMapper.findByUsername(username) != null) throw new BizException("用户名已被注册，换一个试试");
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(req.password()));
        String nick = req.nickname() == null || req.nickname().isBlank() ? username : req.nickname().trim();
        u.setNickname(nick.length() > 50 ? nick.substring(0, 50) : nick);
        u.setEmail("");
        u.setRole("USER");
        u.setTargetRole("");
        u.setTargetCity("");
        userMapper.insert(u);
        return buildAuth(userMapper.findById(u.getId()));
    }

    public Map<String, Object> login(Requests.Login req) {
        User u = userMapper.findByUsername(req.username().trim());
        if (u == null || !passwordEncoder.matches(req.password(), u.getPasswordHash())) {
            throw new BizException("用户名或密码错误");
        }
        return buildAuth(u);
    }

    public Map<String, Object> me(Long userId) {
        User u = userMapper.findById(userId);
        if (u == null) throw new BizException(401, "用户不存在");
        return safeUser(u);
    }

    public Map<String, Object> updateProfile(Long userId, Requests.Profile req) {
        User u = userMapper.findById(userId);
        if (u == null) throw new BizException(401, "用户不存在");
        if (req.nickname() != null && !req.nickname().isBlank()) {
            u.setNickname(clip(req.nickname().trim(), 50));
        }
        if (req.email() != null) u.setEmail(clip(req.email().trim(), 100));
        if (req.targetRole() != null) u.setTargetRole(clip(req.targetRole().trim(), 100));
        if (req.targetCity() != null) u.setTargetCity(clip(req.targetCity().trim(), 60));
        // 薪资：不传（null）保持原值；传空串清空；传数字字符串更新
        if (req.expectedSalaryMin() != null) u.setExpectedSalaryMin(parseSalary(req.expectedSalaryMin(), "期望薪资下限"));
        if (req.expectedSalaryMax() != null) u.setExpectedSalaryMax(parseSalary(req.expectedSalaryMax(), "期望薪资上限"));
        Integer min = u.getExpectedSalaryMin();
        Integer max = u.getExpectedSalaryMax();
        if (min != null && max != null && min > max) {
            throw new BizException("期望薪资下限不能高于上限");
        }
        userMapper.updateProfile(u);
        return safeUser(userMapper.findById(userId));
    }

    private String clip(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    private Integer parseSalary(String raw, String label) {
        if (raw == null || raw.isBlank()) return null;
        int v;
        try {
            v = Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            throw new BizException(label + "需为整数");
        }
        if (v < 0) throw new BizException("期望薪资不能为负数");
        if (v > 10_000_000) throw new BizException(label + "超出合理范围");
        return v;
    }

    private Map<String, Object> buildAuth(User u) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", jwtUtil.generate(u.getId(), u.getUsername(), u.getRole()));
        out.put("user", safeUser(u));
        return out;
    }

    public static Map<String, Object> safeUser(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("nickname", u.getNickname());
        m.put("email", u.getEmail());
        m.put("role", u.getRole());
        m.put("targetRole", u.getTargetRole());
        m.put("targetCity", u.getTargetCity());
        m.put("expectedSalaryMin", u.getExpectedSalaryMin());
        m.put("expectedSalaryMax", u.getExpectedSalaryMax());
        m.put("createdAt", u.getCreatedAt());
        return m;
    }
}
