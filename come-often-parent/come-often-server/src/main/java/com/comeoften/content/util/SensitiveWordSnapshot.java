package com.comeoften.content.util;

import com.comeoften.content.enums.SensitiveWordActionEnum;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * 词库快照。构建完成后只读，热更新以整体替换的方式生效，读路径无锁。
 */
public final class SensitiveWordSnapshot {

    private final long version;

    private final int wordCount;

    private final LocalDateTime builtAt;

    private final SensitiveWordEngine engine;

    public SensitiveWordSnapshot(long version, LocalDateTime builtAt, SensitiveWordEngine engine) {
        this.version = version;
        this.builtAt = builtAt;
        this.engine = engine;
        this.wordCount = engine.wordCount();
    }

    /**
     * 检查评价内容：白名单优先放行，其次 BLOCK 优先于 REVIEW，无命中则放行。
     */
    public SensitiveWordHit check(String text) {
        String normalized = SensitiveWordNormalizer.normalize(text);
        if (normalized.isEmpty() || engine.allowHit(normalized)) {
            return SensitiveWordHit.pass(version);
        }
        Set<SensitiveWordActionEnum> actions = engine.actionsOf(normalized);
        List<String> words = engine.matches(normalized);
        if (actions.contains(SensitiveWordActionEnum.BLOCK)) {
            return SensitiveWordHit.of(SensitiveWordActionEnum.BLOCK, words, version);
        }
        if (actions.contains(SensitiveWordActionEnum.REVIEW)) {
            return SensitiveWordHit.of(SensitiveWordActionEnum.REVIEW, words, version);
        }
        return SensitiveWordHit.pass(version);
    }

    public long getVersion() {
        return version;
    }

    public int getWordCount() {
        return wordCount;
    }

    public LocalDateTime getBuiltAt() {
        return builtAt;
    }
}
