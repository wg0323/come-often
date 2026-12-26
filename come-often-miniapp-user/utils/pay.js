/**
 * 支付适配层：生产走 wx.requestPayment；dev 由后端 dev 入口推进仿真网关订单支付并触发真实回调
 * @author come-often
 * @date 2026-12-26
 */
import { CURRENT_ENV, SERVER_BASE_URL } from '../config/env';

const devSimulatePay = (orderNo) => new Promise((resolve, reject) => {
  wx.request({
    url: `${SERVER_BASE_URL}/api/dev/pay/success?orderNo=${encodeURIComponent(orderNo)}`,
    method: 'POST',
    header: { 'Content-Type': 'application/json' },
    data: {},
    success: (response) => {
      const body = response.data ?? {};
      if (response.statusCode === 200 && body.code === 0) {
        resolve(body.data);
        return;
      }
      reject(new Error(body.message ?? '仿真支付失败'));
    },
    fail: () => reject(new Error('仿真支付服务不可用')),
  });
});

const wxRequestPayment = (payParams) => new Promise((resolve, reject) => {
  if (!payParams || !payParams.paySign) {
    reject(new Error('缺少支付参数，请稍后重试'));
    return;
  }
  wx.requestPayment({
    ...payParams,
    success: resolve,
    fail: (error) => {
      const message = `${error?.errMsg ?? ''}`;
      reject(new Error(message.includes('cancel') ? '已取消支付' : '支付失败'));
    },
  });
});

export const requestPayment = (orderNo, payParams) => {
  if (CURRENT_ENV === 'dev') {
    return devSimulatePay(orderNo);
  }
  return wxRequestPayment(payParams);
};
