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
        u.setNickname(req.nickname() == null || req.nickname().isBlank() ? username : req.nickname().trim());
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
        u.setNickname(blankTo(req.nickname(), u.getNickname()));
        u.setEmail(blankTo(req.email(), ""));
        u.setTargetRole(blankTo(req.targetRole(), ""));
        u.setTargetCity(blankTo(req.targetCity(), ""));
        u.setExpectedSalaryMin(req.expectedSalaryMin());
        u.setExpectedSalaryMax(req.expectedSalaryMax());
        if (req.expectedSalaryMin() != null && req.expectedSalaryMax() != null && req.expectedSalaryMin() > req.expectedSalaryMax()) {
            throw new BizException("期望薪资下限不能高于上限");
        }
        userMapper.updateProfile(u);
        return safeUser(userMapper.findById(userId));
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

    private String blankTo(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v.trim();
    }
}
