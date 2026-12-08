package com.comeoften.content.util;

import com.comeoften.content.enums.SensitiveWordActionEnum;
import com.github.houbb.sensitive.word.bs.SensitiveWordBs;
import com.github.houbb.sensitive.word.support.data.WordDataTree;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * DFA 引擎封装。只加载传入的词条（不加载库内置 6W 词库），黑白名单与常见变体处理交给库选项。
 * 业务代码不直接依赖 sensitive-word 的类。
 */
public final class SensitiveWordEngine {

    private final SensitiveWordBs wordBs;

    private final List<String> allowWords;

    private final Map<String, SensitiveWordActionEnum> actionMap;

    private SensitiveWordEngine(Map<String, SensitiveWordActionEnum> terms) {
        Map<String, SensitiveWordActionEnum> normalized = new HashMap<>();
        for (Map.Entry<String, SensitiveWordActionEnum> entry : terms.entrySet()) {
            String word = SensitiveWordNormalizer.normalize(entry.getKey());
            if (!word.isEmpty() && entry.getValue() != null) {
                normalized.put(word, entry.getValue());
            }
        }
        this.actionMap = Collections.unmodifiableMap(normalized);

        List<String> denyWords = new ArrayList<>();
        List<String> allow = new ArrayList<>();
        for (Map.Entry<String, SensitiveWordActionEnum> entry : normalized.entrySet()) {
            if (entry.getValue() == SensitiveWordActionEnum.ALLOW) {
                allow.add(entry.getKey());
            } else {
                denyWords.add(entry.getKey());
            }
        }
        this.allowWords = Collections.unmodifiableList(allow);

        this.wordBs = SensitiveWordBs.newInstance()
                .wordData(new WordDataTree())
                .wordDataAllow(new WordDataTree())
                .wordDeny(() -> new ArrayList<>(denyWords))
                .wordAllow(() -> new ArrayList<>(allow))
                .ignoreCase(true)
                .ignoreWidth(true)
                .ignoreNumStyle(true)
                .ignoreChineseStyle(true)
                .ignoreEnglishStyle(true)
                .ignoreRepeat(true)
                .init();
    }

    public static SensitiveWordEngine of(Map<String, SensitiveWordActionEnum> terms) {
        return new SensitiveWordEngine(terms);
    }

    /**
     * 白名单命中即放行；白名单词不进黑名单树，单独做子串判断，避免库内黑白名单优先级差异。
     */
    public boolean allowHit(String normalizedText) {
        for (String word : allowWords) {
            if (normalizedText.contains(word)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 命中词（用于留痕）。入参必须是 {@link SensitiveWordNormalizer} 归一化后的文本。
     */
    public List<String> matches(String normalizedText) {
        return new ArrayList<>(new LinkedHashSet<>(wordBs.findAll(normalizedText)));
    }

    /**
     * 命中词的处置动作集合。库返回的命中词可能是变体（重复字符等），归一化后回查词表；
     * 查不到时按 REVIEW 兜底，宁可转人工也不放过。
     */
    public Set<SensitiveWordActionEnum> actionsOf(String normalizedText) {
        Set<SensitiveWordActionEnum> actions = new HashSet<>();
        for (String word : matches(normalizedText)) {
            actions.add(actionOf(word));
        }
        return actions;
    }

    public int wordCount() {
        return actionMap.size();
    }

    private SensitiveWordActionEnum actionOf(String matchedWord) {
        String word = SensitiveWordNormalizer.normalize(matchedWord);
        SensitiveWordActionEnum action = actionMap.get(word);
        if (action != null) {
            return action;
        }
        action = actionMap.get(collapseRepeats(word));
        return action == null ? SensitiveWordActionEnum.REVIEW : action;
    }

    /**
     * 把「色色情」这类连续重复压成「色情」，用于回查词表。
     */
    private static String collapseRepeats(String word) {
        StringBuilder builder = new StringBuilder(word.length());
        int previous = -1;
        for (int i = 0; i < word.length(); ) {
            int codePoint = word.codePointAt(i);
            if (codePoint != previous) {
                builder.appendCodePoint(codePoint);
                previous = codePoint;
            }
            i += Character.charCount(codePoint);
        }
        return builder.toString();
    }
}
