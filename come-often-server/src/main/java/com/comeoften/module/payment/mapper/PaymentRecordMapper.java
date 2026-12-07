package com.comeoften.module.payment.mapper;

import com.comeoften.module.payment.mapper.PaymentRecordMapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.comeoften.module.payment.entity.PaymentRecord;

/**
 * 支付流水 Mapper，out_trade_no 唯一索引保证回调幂等。
 */
public interface PaymentRecordMapper extends BaseMapper<PaymentRecord> {
}
