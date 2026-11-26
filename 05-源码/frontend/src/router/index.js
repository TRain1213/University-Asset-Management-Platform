import { createRouter, createWebHistory } from 'vue-router'
import NotFoundView from '../views/NotFoundView.vue'
import SamplesView from '../views/SamplesView.vue'
import LoginView from '../views/LoginView.vue'
import RegisterView from '../views/RegisterView.vue'
import ProfileView from '../views/ProfileView.vue'
import UsersView from '../views/UsersView.vue'
import LabsView from '../views/LabsView.vue'
import DeviceCategoriesView from '../views/DeviceCategoriesView.vue'
import ConsumableCategoriesView from '../views/ConsumableCategoriesView.vue'
import DeviceModelsView from '../views/DeviceModelsView.vue'
import DevicesView from '../views/DevicesView.vue'
import DeviceApplicationsView from '../views/DeviceApplicationsView.vue'
import AuditRecordsView from '../views/AuditRecordsView.vue'
import BorrowsView from '../views/BorrowsView.vue'
import DeviceReturnsView from '../views/DeviceReturnsView.vue'
import RepairReportsView from '../views/RepairReportsView.vue'
import RepairRecordsView from '../views/RepairRecordsView.vue'
import ConsumablesView from '../views/ConsumablesView.vue'
import InboundOrdersView from '../views/InboundOrdersView.vue'
import StockRecordsView from '../views/StockRecordsView.vue'
import ConsumableApplicationsView from '../views/ConsumableApplicationsView.vue'
import IssueOrdersView from '../views/IssueOrdersView.vue'
import DeviceLedgersView from '../views/DeviceLedgersView.vue'
import ConsumableLedgersView from '../views/ConsumableLedgersView.vue'
import DeviceStatsView from '../views/DeviceStatsView.vue'
import ConsumableStockStatsView from '../views/ConsumableStockStatsView.vue'
import ConsumableIssueStatsView from '../views/ConsumableIssueStatsView.vue'
import HomeView from '../views/HomeView.vue'
import HistoryView from '../views/HistoryView.vue'
import { ensureSession, session } from '../stores/session'

// 路由：概览 + 认证三页（P01—P03）+ 人员管理（P07）+ 实验室管理（P08）+ 分类与型号三页（P09—P11）+ 样板 + 404。
// 需要登录的页面用 meta.requiresAuth 声明，守卫只问会话状态，不做角色判定（角色级在 S11）。
const routes = [
  {
    path: '/',
    name: 'home',
    component: HomeView,
    meta: { title: '首页', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/home/system',
    name: 'home-system',
    component: HomeView,
    meta: { title: '系统管理员首页', requiresAuth: true, roles: ['SYSTEM_ADMIN'] },
  },
  {
    path: '/home/asset',
    name: 'home-asset',
    component: HomeView,
    meta: { title: '资产管理员首页', requiresAuth: true, roles: ['ASSET_ADMIN'] },
  },
  {
    path: '/home/user',
    name: 'home-user',
    component: HomeView,
    meta: { title: '使用人员首页', requiresAuth: true, roles: ['USER'] },
  },
  {
    path: '/history',
    name: 'history',
    component: HistoryView,
    meta: { title: '本人历史', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  { path: '/login', name: 'login', component: LoginView, meta: { title: '登录', guestOnly: true } },
  { path: '/register', name: 'register', component: RegisterView, meta: { title: '注册', guestOnly: true } },
  { path: '/profile', name: 'profile', component: ProfileView, meta: { title: '个人中心', requiresAuth: true } },
  {
    path: '/users',
    name: 'users',
    component: UsersView,
    meta: { title: '人员管理', requiresAuth: true, roles: ['SYSTEM_ADMIN'] },
  },
  {
    path: '/labs',
    name: 'labs',
    component: LabsView,
    meta: { title: '实验室管理', requiresAuth: true, roles: ['SYSTEM_ADMIN'] },
  },
  {
    path: '/device-categories',
    name: 'device-categories',
    component: DeviceCategoriesView,
    meta: { title: '设备类别管理', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/consumable-categories',
    name: 'consumable-categories',
    component: ConsumableCategoriesView,
    meta: { title: '耗材类别管理', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-models',
    name: 'device-models',
    component: DeviceModelsView,
    meta: { title: '设备型号管理', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/devices',
    name: 'devices',
    component: DevicesView,
    meta: { title: '单件设备目录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-applications',
    name: 'device-applications',
    component: DeviceApplicationsView,
    meta: { title: '设备申请与审核', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/audit-records',
    name: 'audit-records',
    component: AuditRecordsView,
    meta: { title: '审核记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-borrows',
    name: 'device-borrows',
    component: BorrowsView,
    meta: { title: '设备借用记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-returns',
    name: 'device-returns',
    component: DeviceReturnsView,
    meta: { title: '设备归还记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/repair-reports',
    name: 'repair-reports',
    component: RepairReportsView,
    meta: { title: '设备报修单', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/repair-records',
    name: 'repair-records',
    component: RepairRecordsView,
    meta: { title: '维修记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/consumables',
    name: 'consumables',
    component: ConsumablesView,
    meta: { title: '耗材目录与库存', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },  {
    path: '/inbound-orders',
    name: 'inbound-orders',
    component: InboundOrdersView,
    meta: { title: '耗材入库单', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/stock-records',
    name: 'stock-records',
    component: StockRecordsView,
    meta: { title: '库存流水', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/consumable-applications',
    name: 'consumable-applications',
    component: ConsumableApplicationsView,
    meta: { title: '耗材领用申请与审核', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/statistics/devices',
    name: 'stats-devices',
    component: DeviceStatsView,
    meta: { title: '设备状态分布', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/statistics/consumable-stock',
    name: 'stats-consumable-stock',
    component: ConsumableStockStatsView,
    meta: { title: '耗材库存统计', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/statistics/consumable-issues',
    name: 'stats-consumable-issues',
    component: ConsumableIssueStatsView,
    meta: { title: '耗材实际领用统计', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/ledgers/devices',
    name: 'ledgers-devices',
    component: DeviceLedgersView,
    meta: { title: '设备台账', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/ledgers/consumables',
    name: 'ledgers-consumables',
    component: ConsumableLedgersView,
    meta: { title: '耗材台账', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/stock-issue-orders',
    name: 'stock-issue-orders',
    component: IssueOrdersView,
    meta: { title: '耗材发放单', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  { path: '/samples', name: 'samples', component: SamplesView, meta: { title: '列表与表单样板' } },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundView, meta: { title: '页面不存在' } },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    return savedPosition || { top: 0 }
  },
})

router.beforeEach(async (to) => {
  if (!to.meta.requiresAuth && !to.meta.guestOnly) return true
  const user = await ensureSession()
  if (to.meta.requiresAuth && !user) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.meta.guestOnly && session.status === 'authed') {
    return { path: '/' }
  }
  if (to.meta.roles && user && !to.meta.roles.includes(user.role)) {
    // 角色不够就回首页，不在这里装作成功；真正的拒绝仍以服务端 403 为准。
    return { path: '/' }
  }
  return true
})

router.afterEach((to) => {
  const base = '实验室资产管控'
  document.title = to.meta && to.meta.title ? to.meta.title + ' · ' + base : base
})

export default router
