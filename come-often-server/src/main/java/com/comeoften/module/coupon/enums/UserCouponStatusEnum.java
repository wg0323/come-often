package com.comeoften.module.coupon.enums;

/**
 * 用户券状态。取值与 user_coupon.status 一致：0-可用，1-已使用，2-已过期。
 */
public enum UserCouponStatusEnum {

    AVAILABLE(0, "可用"),

    USED(1, "已使用"),

    EXPIRED(2, "已过期");

    private final int code;
    private final String description;

    UserCouponStatusEnum(int code, String description) {
        this.code = code;
        this.description = description;
    }

    public int getCode() {
        return code;
    }

    public String getDescription() {
        return description;
    }

    public static UserCouponStatusEnum of(Integer code) {
        if (code == null) {
            return null;
        }
        for (UserCouponStatusEnum status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        return null;
    }

    public static String describe(Integer code) {
        UserCouponStatusEnum status = of(code);
        return status == null ? "" : status.getDescription();
    }
}
