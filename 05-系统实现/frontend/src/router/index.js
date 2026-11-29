import { createRouter, createWebHistory } from 'vue-router'
import { ensureSession, session } from '../stores/session'

const routes = [
  {
    path: '/',
    name: 'home',
    component: () => import('../views/HomeView.vue'),
    meta: { title: '首页', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/home/system',
    name: 'home-system',
    component: () => import('../views/HomeView.vue'),
    meta: { title: '管理员首页', requiresAuth: true, roles: ['SYSTEM_ADMIN', 'ASSET_ADMIN'] },
  },
  {
    path: '/home/asset',
    name: 'home-asset',
    component: () => import('../views/HomeView.vue'),
    meta: { title: '管理员首页', requiresAuth: true, roles: ['SYSTEM_ADMIN', 'ASSET_ADMIN'] },
  },
  {
    path: '/home/user',
    name: 'home-user',
    component: () => import('../views/HomeView.vue'),
    meta: { title: '使用人员首页', requiresAuth: true, roles: ['USER'] },
  },
  {
    path: '/history',
    name: 'history',
    component: () => import('../views/HistoryView.vue'),
    meta: { title: '本人历史', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  { path: '/login', name: 'login', component: () => import('../views/LoginView.vue'), meta: { title: '登录', guestOnly: true } },
  { path: '/register', name: 'register', component: () => import('../views/RegisterView.vue'), meta: { title: '注册', guestOnly: true } },
  { path: '/profile', name: 'profile', component: () => import('../views/ProfileView.vue'), meta: { title: '个人中心', requiresAuth: true } },
  {
    path: '/users',
    name: 'users',
    component: () => import('../views/UsersView.vue'),
    meta: { title: '人员管理', requiresAuth: true, roles: ['SYSTEM_ADMIN', 'ASSET_ADMIN'] },
  },
  {
    path: '/labs',
    name: 'labs',
    component: () => import('../views/LabsView.vue'),
    meta: { title: '实验室管理', requiresAuth: true, roles: ['SYSTEM_ADMIN', 'ASSET_ADMIN'] },
  },
  {
    path: '/device-categories',
    name: 'device-categories',
    component: () => import('../views/DeviceCategoriesView.vue'),
    meta: { title: '设备类别管理', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/consumable-categories',
    name: 'consumable-categories',
    component: () => import('../views/ConsumableCategoriesView.vue'),
    meta: { title: '耗材类别管理', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-models',
    name: 'device-models',
    component: () => import('../views/DeviceModelsView.vue'),
    meta: { title: '设备型号管理', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/devices',
    name: 'devices',
    component: () => import('../views/DevicesView.vue'),
    meta: { title: '单件设备目录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-applications',
    name: 'device-applications',
    component: () => import('../views/DeviceApplicationsView.vue'),
    meta: { title: '设备申请与审核', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/audit-records',
    name: 'audit-records',
    component: () => import('../views/AuditRecordsView.vue'),
    meta: { title: '审核记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-borrows',
    name: 'device-borrows',
    component: () => import('../views/BorrowsView.vue'),
    meta: { title: '设备借用记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/device-returns',
    name: 'device-returns',
    component: () => import('../views/DeviceReturnsView.vue'),
    meta: { title: '设备归还记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/repair-reports',
    name: 'repair-reports',
    component: () => import('../views/RepairReportsView.vue'),
    meta: { title: '设备报修单', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/repair-records',
    name: 'repair-records',
    component: () => import('../views/RepairRecordsView.vue'),
    meta: { title: '维修记录', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/consumables',
    name: 'consumables',
    component: () => import('../views/ConsumablesView.vue'),
    meta: { title: '耗材目录与库存', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/inbound-orders',
    name: 'inbound-orders',
    component: () => import('../views/InboundOrdersView.vue'),
    meta: { title: '耗材入库单', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/stock-records',
    name: 'stock-records',
    component: () => import('../views/StockRecordsView.vue'),
    meta: { title: '库存流水', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/consumable-applications',
    name: 'consumable-applications',
    component: () => import('../views/ConsumableApplicationsView.vue'),
    meta: { title: '耗材领用申请与审核', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/statistics/devices',
    name: 'stats-devices',
    component: () => import('../views/DeviceStatsView.vue'),
    meta: { title: '设备状态分布', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/statistics/consumable-stock',
    name: 'stats-consumable-stock',
    component: () => import('../views/ConsumableStockStatsView.vue'),
    meta: { title: '耗材库存统计', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/statistics/consumable-issues',
    name: 'stats-consumable-issues',
    component: () => import('../views/ConsumableIssueStatsView.vue'),
    meta: { title: '耗材实际领用统计', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/ledgers/devices',
    name: 'ledgers-devices',
    component: () => import('../views/DeviceLedgersView.vue'),
    meta: { title: '设备台账', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/ledgers/consumables',
    name: 'ledgers-consumables',
    component: () => import('../views/ConsumableLedgersView.vue'),
    meta: { title: '耗材台账', requiresAuth: true, roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  {
    path: '/stock-issue-orders',
    name: 'stock-issue-orders',
    component: () => import('../views/IssueOrdersView.vue'),
    meta: { title: '耗材发放单', requiresAuth: true, roles: ['USER', 'ASSET_ADMIN', 'SYSTEM_ADMIN'] },
  },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('../views/NotFoundView.vue'), meta: { title: '页面不存在' } },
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
    return { path: '/' }
  }
  return true
})

router.afterEach((to) => {
  const base = '实验室资产管控'
  document.title = to.meta && to.meta.title ? to.meta.title + ' · ' + base : base
})

export default router
