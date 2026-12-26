package com.comeoften.balance.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.comeoften.balance.entity.RechargeOrder;
import org.apache.ibatis.annotations.Select;

/**
 * 储值充值订单 Mapper。
 */
public interface RechargeOrderMapper extends BaseMapper<RechargeOrder> {

    @Select("SELECT id, recharge_no, member_id, amount, gift_amount, status, pay_channel, trade_no, "
            + "paid_time, close_time, expire_time, notify_time, is_deleted, create_time, update_time "
            + "FROM recharge_order WHERE recharge_no = #{rechargeNo} AND is_deleted = 0")
    RechargeOrder selectByRechargeNo(String rechargeNo);
}
