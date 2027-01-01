package com.camp.notification.domain.model;

import java.util.Map;

/** 消息模板：{name} 占位符渲染。模板正文后续落库可热改。 */
public record NotifyTemplate(String code, String title, String body) {

    public String renderBody(Map<String, String> variables) {
        String result = body;
        for (Map.Entry<String, String> e : variables.entrySet()) {
            result = result.replace("{" + e.getKey() + "}", e.getValue());
        }
        return result;
    }
}
