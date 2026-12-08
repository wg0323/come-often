package com.comeoften.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 内容安全配置。词库默认只加载运营自建词，内置词库是否加载由 load-default-words 控制。
 */
@Data
@Component
@ConfigurationProperties(prefix = "comeoften.content")
public class SensitiveWordProperties {

    /** 总开关，关闭后 check 一律放行。 */
    private boolean enabled = true;

    /** 兜底任务比对版本间隔，单位毫秒。 */
    private long reloadIntervalMs = 60000;

    /** DB 无词条时是否用 classpath 默认词库兜底。 */
    private boolean loadDefaultWords = true;

    /** 保存/删除词条后是否自动发布，默认开启，避免"保存了但没发布"。 */
    private boolean autoPublishOnSave = true;

    /** Redis 发布订阅频道。 */
    private String versionChannel = "comeoften:content:word-version";

    /** review.hit_words 列宽。 */
    private int hitWordsMaxLength = 255;
}
