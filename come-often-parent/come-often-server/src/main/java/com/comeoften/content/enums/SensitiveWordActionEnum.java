package com.comeoften.content.enums;

/**
 * 敏感词处置动作。BLOCK 直接拒收，REVIEW 转人工审核，ALLOW 为白名单放行。
 */
public enum SensitiveWordActionEnum {

    BLOCK("拒收"),

    REVIEW("转人工审核"),

    ALLOW("白名单放行");

    private final String description;

    SensitiveWordActionEnum(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public static SensitiveWordActionEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (SensitiveWordActionEnum action : values()) {
            if (action.name().equals(code)) {
                return action;
            }
        }
        return null;
    }
}
