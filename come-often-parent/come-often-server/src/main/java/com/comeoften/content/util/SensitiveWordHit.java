package com.comeoften.content.util;

import com.comeoften.content.enums.SensitiveWordActionEnum;

import java.util.Collections;
import java.util.List;

/**
 * 一次内容检查的结果。action 为 null 表示放行；words 只用于后台留痕。
 */
public final class SensitiveWordHit {

    private static final String WORD_SEPARATOR = ",";

    private final SensitiveWordActionEnum action;

    private final List<String> words;

    private final long version;

    private SensitiveWordHit(SensitiveWordActionEnum action, List<String> words, long version) {
        this.action = action;
        this.words = words == null ? Collections.emptyList() : Collections.unmodifiableList(words);
        this.version = version;
    }

    public static SensitiveWordHit pass(long version) {
        return new SensitiveWordHit(null, Collections.emptyList(), version);
    }

    public static SensitiveWordHit of(SensitiveWordActionEnum action, List<String> words, long version) {
        return new SensitiveWordHit(action, words, version);
    }

    public boolean isBlocked() {
        return action == SensitiveWordActionEnum.BLOCK;
    }

    public boolean isReview() {
        return action == SensitiveWordActionEnum.REVIEW;
    }

    public SensitiveWordActionEnum getAction() {
        return action;
    }

    public List<String> getWords() {
        return words;
    }

    public long getVersion() {
        return version;
    }

    /**
     * 逗号拼接并按列宽截断，用于 review.hit_words。
     */
    public String joinedWords(int maxLength) {
        String joined = String.join(WORD_SEPARATOR, words);
        if (joined.length() <= maxLength) {
            return joined;
        }
        return joined.substring(0, maxLength);
    }
}
