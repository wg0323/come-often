package com.comeoften.merchant.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.comeoften.merchant.service.MerchantWorkbenchService;
import com.comeoften.merchant.vo.WorkbenchSummaryVO;
import com.comeoften.order.enums.OrderStatusEnum;
import com.comeoften.order.entity.TradeOrder;
import com.comeoften.order.mapper.TradeOrderMapper;
import com.comeoften.reservation.enums.ReservationStatusEnum;
import com.comeoften.reservation.entity.Reservation;
import com.comeoften.reservation.mapper.ReservationMapper;
import com.comeoften.store.entity.Store;
import com.comeoften.store.mapper.StoreMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 工作台概览实现。全部为 count / sum 聚合，不加载明细。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MerchantWorkbenchServiceImpl implements MerchantWorkbenchService {

    private final TradeOrderMapper tradeOrderMapper;

    private final ReservationMapper reservationMapper;

    private final StoreMapper storeMapper;

    @Override
    public WorkbenchSummaryVO summary(Long storeId) {
        WorkbenchSummaryVO vo = new WorkbenchSummaryVO();
        Store store = storeMapper.selectById(storeId);
        vo.setStoreName(store == null ? "" : store.getStoreName());
        vo.setPendingAcceptCount(countOrders(storeId, OrderStatusEnum.PAID));
        vo.setCookingCount(countOrders(storeId, OrderStatusEnum.ACCEPTED));
        vo.setReadyCount(countOrders(storeId, OrderStatusEnum.READY));
        LocalDate today = LocalDate.now();
        LocalDateTime from = today.atStartOfDay();
        LocalDateTime to = today.plusDays(1L).atStartOfDay();
        BigDecimal revenue = tradeOrderMapper.sumStorePaidAmount(storeId, from, to);
        vo.setTodayRevenue(revenue == null ? BigDecimal.ZERO : revenue);
        vo.setTodayReservationCount(reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getStoreId, storeId)
                .eq(Reservation::getReserveDate, today)
                .ne(Reservation::getStatus, ReservationStatusEnum.CANCELLED.name())));
        log.debug("工作台概览查询完成: storeId={}, pending={}, cooking={}, ready={}",
                storeId, vo.getPendingAcceptCount(), vo.getCookingCount(), vo.getReadyCount());
        return vo;
    }

    private Long countOrders(Long storeId, OrderStatusEnum status) {
        return tradeOrderMapper.selectCount(new LambdaQueryWrapper<TradeOrder>()
                .eq(TradeOrder::getStoreId, storeId)
                .eq(TradeOrder::getStatus, status.name()));
    }
}
