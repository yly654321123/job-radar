package com.jobradar.common;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsClientErrorsTo400() {
        MethodArgumentTypeMismatchException type = new MethodArgumentTypeMismatchException(
                "abc", Long.class, "id", null, new IllegalArgumentException("abc"));
        assertEquals(400, handler.handleTypeMismatch(type).getCode());
        assertTrue(handler.handleTypeMismatch(type).getMessage().contains("id"));

        assertEquals(400, handler.handleUnreadable(new HttpMessageNotReadableException("bad json")).getCode());
        assertEquals(400, handler.handleMissingParam(new MissingServletRequestParameterException("file", "MultipartFile")).getCode());
        assertEquals(400, handler.handleIntegrity(new DataIntegrityViolationException("too long")).getCode());
        assertEquals(400, handler.handleIllegalArgument(new IllegalArgumentException("参数不合法")).getCode());
    }

    @Test
    void mapsMultipartErrorsTo400() {
        MissingServletRequestPartException missing = new MissingServletRequestPartException("file");
        Result<Void> r = handler.handleMissingPart(missing);
        assertEquals(400, r.getCode());
        assertTrue(r.getMessage().contains("file"));
        assertEquals(400, handler.handleMultipart(new MultipartException("bad boundary")).getCode());
    }

    @Test
    void mapsMethodAndPathErrors() {
        assertEquals(405, handler.handleMethodNotSupported(new HttpRequestMethodNotSupportedException("POST")).getCode());
        assertEquals(404, handler.handleNotFound(new NoResourceFoundException(HttpMethod.GET, "/api/nope")).getCode());
    }

    @Test
    void mapsUnsupportedMediaTypeTo415() {
        Result<Void> r = handler.handleMediaTypeNotSupported(
                new HttpMediaTypeNotSupportedException("text/plain"));
        assertEquals(415, r.getCode());
        assertTrue(r.getMessage().contains("application/json"));
    }

    @Test
    void keepsBusinessErrorCodes() {
        assertEquals(404, handler.handleBiz(new BizException(404, "岗位不存在或无权访问")).getCode());
    }
}
