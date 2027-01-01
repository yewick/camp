package com.camp.shared.port;

import java.util.Map;

/** 通知出站端口：按模板编码渲染并发送给接收人。由 camp-notification 实现。 */
public interface NotifyPort {

    void send(String templateCode, String receiver, Map<String, String> variables);
}
