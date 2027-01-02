package com.camp.shared.model;

/** 资源/工单等聚合不存在：由入站适配器映射为 HTTP 404。 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
