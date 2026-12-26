/**
 * 顾客端储值接口：账户概览（含赠送档位）、充值预下单、充值状态查询与流水
 * @author come-often
 * @date 2026-11-10
 */
import request from '../utils/request';

export const getBalanceAccount = () => request('/balance/account');

export const rechargeBalance = (amount) => request('/balance/recharge', {
  method: 'POST',
  data: { amount },
});

export const getRechargeStatus = (rechargeNo) => request(`/balance/recharge/${rechargeNo}`);

export const getBalanceRecords = (params = {}) => request('/balance/record/page', { data: params });
