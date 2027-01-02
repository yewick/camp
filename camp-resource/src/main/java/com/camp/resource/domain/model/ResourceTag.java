package com.camp.resource.domain.model;

/**
 * 资源标签值对象：通用标签 k=v，以及云厂商系统标签（如 createdBy、acs:xxx）。
 * 同一资源同一 key 只保留一个值，写入即覆盖。
 */
public record ResourceTag(String key, String value) {

    public ResourceTag {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("标签 key 不能为空");
        if (value == null) throw new IllegalArgumentException("标签 value 不能为空");
        key = key.trim();
        value = value.trim();
    }

    public String asText() {
        return key + "=" + value;
    }
}
