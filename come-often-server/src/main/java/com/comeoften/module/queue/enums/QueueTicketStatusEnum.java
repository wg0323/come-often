package com.comeoften.module.queue.enums;

/**
 * 排队号状态。与 queue_ticket.status 一一对应，跨天不再复用的号由运营侧置 EXPIRED。
 */
public enum QueueTicketStatusEnum {

    WAITING("等待中"),

    CALLED("已叫号"),

    SEATED("已入座"),

    CANCELLED("已取消"),

    EXPIRED("已过号");

    private final String description;

    QueueTicketStatusEnum(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public static String describe(String code) {
        if (code == null) {
            return "";
        }
        for (QueueTicketStatusEnum status : values()) {
            if (status.name().equals(code)) {
                return status.getDescription();
            }
        }
        return code;
    }
}
