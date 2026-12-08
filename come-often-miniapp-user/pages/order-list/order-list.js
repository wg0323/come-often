/**
 * 订单列表页：全部 / 进行中 / 已完成 / 退款售后 + 触底分页。
 * 「进行中」合并待支付、待上菜、待自提；「我的」页「待评价」入口复用「已完成」Tab 并附加 needReview 过滤。
 * @author come-often
 * @date 2026-11-09
 */
import { getOrders } from '../../api/orderApi';

/** needReview 表示在「已完成」Tab 上只看「已完成且未评价」的订单 */
const TABS = [
  { key: '', label: '全部' },
  { key: 'CREATED,PAID,ACCEPTED,READY', label: '进行中' },
  { key: 'COMPLETED,CANCELLED', label: '已完成' },
  { key: 'REFUNDING,REFUNDED', label: '退款售后' },
];

const REVIEW_TAB_KEY = 'COMPLETED,CANCELLED';

const PAGE_SIZE = 10;

Page({
  data: {
    tabs: TABS,
    activeTab: '',
    activeTabIndex: 0,
    needReview: false,
    status: '',
    orders: [],
    current: 1,
    hasMore: true,
    loading: false,
    loaded: false,
  },

  /** 「我的」订单宫格带 tab 进来时直接落到对应 Tab，未命中则留在「全部」 */
  onLoad(options = {}) {
    const tab = this.decodeTab(options.tab);
    const needReview = options.needReview === '1' || options.needReview === 'true';
    let index = TABS.findIndex((item) => item.key === tab);
    // 待评价入口：Tab 复用「已完成」，只加过滤条件；兼容早期只传 tab=COMPLETED 的入口
    if (needReview || tab === 'COMPLETED') {
      index = TABS.findIndex((item) => item.key === REVIEW_TAB_KEY);
    }
    if (index >= 0) {
      const status = this.decodeTab(options.status);
      this.setData({
        activeTab: TABS[index].key,
        activeTabIndex: index,
        needReview: needReview || tab === 'COMPLETED',
        // 宫格「待支付」复用「进行中」Tab，但只查 CREATED，所以允许 status 覆盖 Tab 状态
        status: status || TABS[index].key,
      });
    }
  },

  /** 宫格里带逗号的状态组合会编码成 %2C，这里解码后再与 TABS.key 比对 */
  decodeTab(rawTab) {
    if (!rawTab) {
      return '';
    }
    try {
      return decodeURIComponent(rawTab);
    } catch (error) {
      return rawTab;
    }
  },

  async onShow() {
    await getApp().globalData.loginReady;
    await this.loadOrders(true);
  },

  async loadOrders(reset) {
    if (this.data.loading) {
      return;
    }
    const current = reset ? 1 : this.data.current + 1;
    this.setData({ loading: true });
    try {
      const params = { current, size: PAGE_SIZE };
      if (this.data.needReview) {
        // 待评价由后端按「已完成 + 评价表无记录」组合判定，不再传 status
        params.needReview = true;
      } else if (this.data.status) {
        params.status = this.data.status;
      }
      const page = await getOrders(params);
      const records = page.records ?? [];
      const orders = reset ? records : this.data.orders.concat(records);
      this.setData({
        orders,
        current,
        hasMore: orders.length < (page.total ?? 0),
        loaded: true,
      });
    } catch (error) {
      wx.showToast({ title: error.message ?? '订单加载失败', icon: 'none' });
    } finally {
      this.setData({ loading: false });
    }
  },

  onTabChange(event) {
    const { key } = event.currentTarget.dataset;
    if (key === this.data.activeTab && !this.data.needReview && !this.data.status) {
      return;
    }
    const index = TABS.findIndex((item) => item.key === key);
    this.setData({
      activeTab: key,
      activeTabIndex: index,
      needReview: false,
      status: key,
      orders: [],
      current: 1,
      hasMore: true,
    }, () => {
      this.loadOrders(true);
    });
  },

  onTapOrder(event) {
    const { orderNo } = event.currentTarget.dataset;
    wx.navigateTo({ url: `/packageOrder/pages/order-detail/order-detail?orderNo=${orderNo}` });
  },

  /** catchtap：卡片本身点了进详情，这里只进评价页 */
  onGoReview(event) {
    const { orderNo } = event.currentTarget.dataset;
    wx.navigateTo({ url: `/packageOrder/pages/review/review?orderNo=${orderNo}` });
  },

  onGoDish() {
    wx.switchTab({ url: '/pages/dish-list/dish-list' });
  },

  onReachBottom() {
    if (this.data.hasMore && !this.data.loading) {
      this.loadOrders(false);
    }
  },
});
