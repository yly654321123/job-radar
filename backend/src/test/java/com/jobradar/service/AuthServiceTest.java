package com.jobradar.service;

import com.jobradar.common.BizException;
import com.jobradar.common.JwtUtil;
import com.jobradar.dto.Requests;
import com.jobradar.mapper.UserMapper;
import com.jobradar.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private UserMapper userMapper;
    private AuthService authService;
    private User stored;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtUtil jwtUtil = mock(JwtUtil.class);
        authService = new AuthService(userMapper, encoder, jwtUtil);

        stored = new User();
        stored.setId(1L);
        stored.setUsername("yang");
        stored.setNickname("小杨");
        stored.setEmail("old@example.com");
        stored.setRole("USER");
        stored.setTargetRole("后端开发");
        stored.setTargetCity("杭州");
        stored.setExpectedSalaryMin(12000);
        stored.setExpectedSalaryMax(18000);
        when(userMapper.findById(1L)).thenReturn(stored);
    }

    @Test
    @DisplayName("只提交昵称时，其余资料与期望薪资保持不变")
    void partialUpdateKeepsOtherFields() {
        Map<String, Object> out = authService.updateProfile(1L,
                new Requests.Profile("  小杨同学 ", null, null, null, null, null));

        assertEquals("小杨同学", stored.getNickname());
        assertEquals("old@example.com", stored.getEmail());
        assertEquals("后端开发", stored.getTargetRole());
        assertEquals("杭州", stored.getTargetCity());
        assertEquals(12000, stored.getExpectedSalaryMin());
        assertEquals(18000, stored.getExpectedSalaryMax());
        verify(userMapper).updateProfile(stored);
        assertEquals("小杨同学", out.get("nickname"));
    }

    @Test
    @DisplayName("空白昵称会被忽略，不会把已有昵称覆盖为空")
    void blankNicknameIsIgnored() {
        authService.updateProfile(1L, new Requests.Profile("   ", "", null, null, null, null));

        assertEquals("小杨", stored.getNickname());
        assertEquals("", stored.getEmail());
        verify(userMapper).updateProfile(stored);
    }

    @Test
    @DisplayName("薪资字符串可更新、可清空，且与另一侧组合校验")
    void salaryCanBeUpdatedAndCleared() {
        authService.updateProfile(1L, new Requests.Profile(null, null, null, null, "20000", "25000"));
        assertEquals(20000, stored.getExpectedSalaryMin());
        assertEquals(25000, stored.getExpectedSalaryMax());

        authService.updateProfile(1L, new Requests.Profile(null, null, null, null, "", ""));
        assertNull(stored.getExpectedSalaryMin());
        assertNull(stored.getExpectedSalaryMax());
    }

    @Test
    @DisplayName("薪资下限高于上限、非数字、负数时拒绝保存")
    void invalidSalaryIsRejected() {
        assertThrows(BizException.class, () -> authService.updateProfile(1L,
                new Requests.Profile(null, null, null, null, "20000", "10000")));
        assertThrows(BizException.class, () -> authService.updateProfile(1L,
                new Requests.Profile(null, null, null, null, "abc", null)));
        assertThrows(BizException.class, () -> authService.updateProfile(1L,
                new Requests.Profile(null, null, null, null, "-1", null)));
        verify(userMapper, never()).updateProfile(any());
    }
}
