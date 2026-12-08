package com.comeoften.content.service.impl;

import com.comeoften.content.service.SensitiveWordService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 词库版本广播监听：收到消息后只做版本比对，版本没变不重复重建。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SensitiveWordVersionListener implements MessageListener {

    private final SensitiveWordService sensitiveWordService;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String version = new String(message.getBody(), StandardCharsets.UTF_8);
        log.info("收到敏感词库版本广播 version={}", version);
        try {
            sensitiveWordService.reloadIfChanged();
        } catch (Exception e) {
            log.error("敏感词库热更新处理失败，等待兜底任务重试", e);
        }
    }
}
