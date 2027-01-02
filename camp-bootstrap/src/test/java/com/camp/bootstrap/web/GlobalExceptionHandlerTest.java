package com.camp.bootstrap.web;

import com.camp.shared.model.NotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void notFoundMapsTo404() {
        ProblemDetail pd = handler.notFound(new NotFoundException("资源不存在: 999"));
        assertEquals(404, pd.getStatus());
        assertEquals("资源不存在: 999", pd.getDetail());
    }

    @Test
    void illegalStateMapsTo400() {
        ProblemDetail pd = handler.conflict(new IllegalStateException(
                "资源 i-1 不允许从 RUNNING 转移到 PENDING_CONFIRM"));
        assertEquals(400, pd.getStatus());
        assertTrue(pd.getDetail().contains("不允许从 RUNNING"));
    }

    @Test
    void illegalArgumentMapsTo400() {
        ProblemDetail pd = handler.badRequest(new IllegalArgumentException("标签 key 不能为空"));
        assertEquals(400, pd.getStatus());
        assertEquals("标签 key 不能为空", pd.getDetail());
    }

    @Test
    void unreadableBodyMapsTo400WithChinesePrefix() {
        ProblemDetail pd = handler.badRequest(
                new HttpMessageNotReadableException("JSON parse error"));
        assertEquals(400, pd.getStatus());
        assertTrue(pd.getDetail().startsWith("请求体格式非法"));
    }

    @Test
    void unexpectedMapsTo500WithoutLeakingMessage() {
        ProblemDetail pd = handler.internal(new RuntimeException("db down"));
        assertEquals(500, pd.getStatus());
        assertEquals("服务器内部错误", pd.getDetail());
    }
}
