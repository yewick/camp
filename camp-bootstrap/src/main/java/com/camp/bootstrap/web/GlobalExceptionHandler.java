package com.camp.bootstrap.web;

import com.camp.shared.model.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 统一错误响应（RFC 7807 ProblemDetail）：
 * 不存在 → 404，状态机冲突/请求体非法/参数类型不符 → 400，其余 → 500。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail notFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(IllegalStateException.class)
    public ProblemDetail conflict(IllegalStateException e) {
        return problem(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    public ProblemDetail badRequest(Exception e) {
        return problem(HttpStatus.BAD_REQUEST, rootMessage(e));
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail internal(Exception e) {
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "服务器内部错误");
    }

    private ProblemDetail problem(HttpStatus status, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(status.getReasonPhrase());
        return pd;
    }

    /** Jackson 解析异常的 message 很长（含位置信息），取最内层原因。 */
    private String rootMessage(Exception e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getMessage() == null) {
            cause = cause.getCause();
        }
        String msg = cause.getMessage();
        if (e instanceof HttpMessageNotReadableException) {
            return msg == null ? "请求体格式非法" : "请求体格式非法: " + msg;
        }
        return msg;
    }
}
