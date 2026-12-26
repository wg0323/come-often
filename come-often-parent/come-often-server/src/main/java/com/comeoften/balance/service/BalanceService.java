package com.comeoften.balance.service;

import com.comeoften.balance.dto.BalanceRechargeDTO;
import com.comeoften.balance.vo.BalanceAccountVO;
import com.comeoften.balance.vo.BalanceRechargeVO;
import com.comeoften.balance.vo.BalanceRecordVO;
import com.comeoften.common.PageResult;
import com.comeoften.framework.integration.pay.model.PayNotifyResult;

import java.math.BigDecimal;

/**
 * 会员储值。余额的唯一事实源是 {@code member_balance}，每次变动都在同一事务里写一条流水。
 */
public interface BalanceService {

    /**
     * 账户概览，含充值档位；无账户时返回零值账户。
     */
    BalanceAccountVO account(Long memberId);

    /**
     * 创建充值单并预下单，返回小程序调起支付参数；支付成功回调后入账。
     */
    BalanceRechargeVO recharge(Long memberId, BalanceRechargeDTO dto);

    /**
     * 查询本人充值单状态，用于小程序轮询支付结果。
     */
    BalanceRechargeVO rechargeStatus(Long memberId, String rechargeNo);

    /**
     * 顾客端储值流水。
     */
    PageResult<BalanceRecordVO> recordPage(Long memberId, Long current, Long size);

    /**
     * 可用余额，无账户返回 0。
     */
    BigDecimal availableOf(Long memberId);

    /**
     * 下单抵扣：带余额条件的实扣，余额不足抛 30064。
     */
    BigDecimal deductForOrder(Long memberId, String orderNo, BigDecimal amount);

    /**
     * 取消 / 超时退回抵扣，幂等。
     */
    void rollbackForOrder(Long memberId, String orderNo);

    /**
     * 整单退款把余额抵扣部分退回，幂等。
     */
    void refundForOrder(Long memberId, String orderNo, BigDecimal orderBalanceAmount);

    /**
     * 判断商户单号是否为储值充值单。
     */
    boolean isRechargeOrder(String rechargeNo);

    /**
     * 处理充值成功回调：校验金额、CAS 置已支付并写本金/赠送两条幂等流水。
     */
    void applyRechargeNotify(PayNotifyResult notify);

    /**
     * dev 仿真推进充值单支付并等待回调入账。
     */
    Object simulateRechargeSuccess(String rechargeNo);

    /**
     * 充值单查单/关单补偿，返回本次状态变更条数。
     */
    int compensatePendingRecharges();
}
