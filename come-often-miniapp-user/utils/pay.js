/**
 * 支付适配层：生产走 wx.requestPayment；dev 弹出模拟成功 / 取消 / 失败三态并调用后端 dev 入口推进仿真网关
 * @author come-often
 * @date 2026-12-26
 */
import { CURRENT_ENV, SERVER_BASE_URL } from '../config/env';

const DEV_CHOICES = ['模拟支付成功', '模拟取消', '模拟支付失败'];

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

const chooseDevPayResult = (orderNo) => new Promise((resolve, reject) => {
  wx.showActionSheet({
    itemList: DEV_CHOICES,
    success: (result) => {
      if (result.tapIndex === 0) {
        devSimulatePay(orderNo).then(resolve).catch(reject);
        return;
      }
      reject(new Error(result.tapIndex === 1 ? '已取消支付' : '支付失败'));
    },
    fail: () => reject(new Error('已取消支付')),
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
    return chooseDevPayResult(orderNo);
  }
  return wxRequestPayment(payParams);
};
