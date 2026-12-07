package com.comeoften.module.reservation.constant;

import com.comeoften.module.reservation.enums.ReservationStatusEnum;

import com.comeoften.common.BizException;
import com.comeoften.common.ErrorCode;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * 预约状态迁移表。合法迁移集中在这里，Service 不散落 if 判断；
 * 真正的并发判据仍是带旧状态条件的 UPDATE。
 */
public final class ReservationStatusTransition {

    private static final Map<ReservationStatusEnum, Set<ReservationStatusEnum>> ALLOWED;

    static {
        Map<ReservationStatusEnum, Set<ReservationStatusEnum>> allowed = new EnumMap<>(ReservationStatusEnum.class);
        allowed.put(ReservationStatusEnum.PENDING, EnumSet.of(ReservationStatusEnum.CONFIRMED,
                ReservationStatusEnum.CHECKED_IN, ReservationStatusEnum.NO_SHOW, ReservationStatusEnum.CANCELLED));
        allowed.put(ReservationStatusEnum.CONFIRMED, EnumSet.of(ReservationStatusEnum.CHECKED_IN,
                ReservationStatusEnum.NO_SHOW, ReservationStatusEnum.CANCELLED));
        allowed.put(ReservationStatusEnum.CHECKED_IN, Collections.emptySet());
        allowed.put(ReservationStatusEnum.NO_SHOW, Collections.emptySet());
        allowed.put(ReservationStatusEnum.CANCELLED, Collections.emptySet());
        ALLOWED = Collections.unmodifiableMap(allowed);
    }

    private ReservationStatusTransition() {
    }

    public static boolean canTransit(String fromCode, String toCode) {
        ReservationStatusEnum from = ReservationStatusEnum.of(fromCode);
        ReservationStatusEnum to = ReservationStatusEnum.of(toCode);
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED.getOrDefault(from, Collections.emptySet()).contains(to);
    }

    /**
     * 前置校验，快速失败并给出业务码；并发安全仍由 SQL 条件更新保证。
     */
    public static void require(String fromCode, String toCode) {
        if (!canTransit(fromCode, toCode)) {
            throw new BizException(ErrorCode.RESERVATION_STATUS_INVALID);
        }
    }
}
