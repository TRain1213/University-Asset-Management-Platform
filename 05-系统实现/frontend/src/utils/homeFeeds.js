import { shortTimeDash as shortTime } from './format'
import { listDeviceApplications } from '../api/deviceApplications'
import { listConsumableApplications } from '../api/consumableApplications'
import { listDeviceReturns } from '../api/deviceReturns'
import { listRepairReports } from '../api/repairs'
import { listInboundOrders } from '../api/inbound'
import { listConsumables } from '../api/consumables'
import { listStockRecords } from '../api/stockRecords'
import { listMyBorrows } from '../api/borrows'
import { listBusinessLogs, listMyRecords } from '../api/home'

export const STATUS_LABELS = {
  PENDING: '待审核',
  WAIT_REVIEW: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  NOT_LENT: '未借出',
  WAIT_LEND: '待借出',
  BORROWED: '借用中',
  RETURN_PENDING: '待确认',
  PARTIALLY_RETURNED: '部分已还',
  RETURNED: '已归还',
  NOT_ISSUED: '待发放',
  WAIT_ISSUE: '待发放',
  ISSUED: '已发放',
  CONFIRMED: '已确认',
  REPORTED: '待处理',
  PROCESSING: '处理中',
  COMPLETED: '已完成',
  POSTED: '已入账',
}

export const ACTION_LABELS = {
  USER_CREATED: '新增人员',
  USER_STATUS_CHANGED: '人员启停',
  USER_ASSIGNMENT_CHANGED: '人员分配',
  USER_DELETED: '删除人员',
  LAB_CREATED: '新增实验室',
  LAB_UPDATED: '修改实验室',
  LAB_STATUS_CHANGED: '实验室启停',
  DEVICE_CREATED: '设备登记',
  DEVICE_UPDATED: '设备修改',
  DEVICE_DELETED: '设备删除',
  DEVICE_APPLY_SUBMITTED: '提交设备申请',
  DEVICE_APPLY_APPROVED: '设备申请通过',
  DEVICE_APPLY_REJECTED: '设备申请驳回',
  DEVICE_APPLY_LENT: '整单借出',
  DEVICE_RETURN_REGISTERED: '登记归还',
  DEVICE_RETURN_CONFIRMED: '确认归还',
  REPAIR_REPORTED: '报修登记',
  REPAIR_PROCESSING_STARTED: '开始维修',
  REPAIR_COMPLETED: '维修结案',
  CONSUMABLE_CREATED: '耗材建档',
  CONSUMABLE_UPDATED: '耗材修改',
  INBOUND_ORDER_POSTED: '耗材入库',
  CONSUMABLE_APPLY_SUBMITTED: '提交领用申请',
  CONSUMABLE_APPLY_APPROVED: '领用通过',
  CONSUMABLE_APPLY_REJECTED: '领用驳回',
  CONSUMABLE_ISSUED: '耗材发放',
  LEDGER_UPDATED: '台账维护',
}

export const statusOf = (v) => (v ? STATUS_LABELS[v] || v : '')
export const actionOf = (c) => (c ? ACTION_LABELS[c] || c : '')

function windowOfDays(days) {
  const end = new Date()
  const start = new Date(end.getTime() - days * 24 * 3600 * 1000)
  return { startAt: start.toISOString(), endAt: end.toISOString() }
}

function deviceApplyRow(r, includeApplicant) {
  const items = r.items || []
  const first = items[0] || {}
  const title = first.deviceNameSnapshot || (first.device && first.device.deviceName) || first.assetNoSnapshot || r.applyNo
  const metaParts = includeApplicant
    ? [r.applicant && r.applicant.name, r.labNameSnapshot, r.applyNo]
    : [r.labNameSnapshot, r.applyNo, r.purpose]
  return {
    id: 'da-' + r.id,
    main: items.length > 1 ? `${title} 等 ${items.length} 件` : title,
    meta: metaParts.filter(Boolean).join(' · '),
    when: shortTime(r.submittedAt),
    status: statusOf(r.progress || 'PENDING'),
    to: { path: '/device-applications', query: { q: r.applyNo } },
  }
}

function consumableApplyRow(r, includeApplicant) {
  const item = (r.items && r.items[0]) || {}
  const thing = item.consumable || {}
  const qty = item.appliedQuantity !== undefined ? item.appliedQuantity + (thing.unit || '') : ''
  const metaParts = includeApplicant
    ? [r.applicant && r.applicant.name, qty, r.applyNo]
    : [qty, r.applyNo]
  return {
    id: 'ca-' + r.id,
    main: thing.name || item.consumableNameSnapshot || r.applyNo,
    meta: metaParts.filter(Boolean).join(' · '),
    when: shortTime(r.submittedAt),
    status: statusOf(r.progress || 'PENDING'),
    to: { path: '/consumable-applications', query: { q: r.applyNo } },
  }
}

function repairRow(r) {
  return {
    id: 'rp-' + r.id,
    main: (r.device && r.device.deviceName) || r.deviceNameSnapshot || r.reportNo,
    meta: [r.reportNo, String(r.faultDescription || '').slice(0, 20)].filter(Boolean).join(' · '),
    when: shortTime(r.reportedAt),
    status: statusOf(r.status),
    to: { path: '/repair-reports', query: { q: r.reportNo } },
  }
}

export const HOME_FEEDS = {
  deviceApplyPending: {
    title: '待审核设备申请',
    hint: '通过 / 驳回都在申请页办理',
    to: { path: '/device-applications', query: { reviewStatus: 'PENDING' } },
    empty: '没有待审核的设备申请',
    fetch: async () => (await listDeviceApplications({ page: 1, size: 5, reviewStatus: 'PENDING' })).data,
    row: (r) => deviceApplyRow(r, true),
  },
  consumableApplyPending: {
    title: '待审核耗材领用',
    hint: '同一时刻只审一单',
    to: { path: '/consumable-applications', query: { reviewStatus: 'PENDING' } },
    empty: '没有待审核的领用申请',
    fetch: async () => (await listConsumableApplications({ page: 1, size: 5, reviewStatus: 'PENDING' })).data,
    row: (r) => consumableApplyRow(r, true),
  },
  returnPending: {
    title: '待确认归还',
    hint: '确认前设备仍占用',
    to: { path: '/device-returns', query: { status: 'PENDING' } },
    empty: '没有待确认的归还',
    fetch: async () => (await listDeviceReturns({ page: 1, size: 5, status: 'PENDING' })).data,
    row: (r) => ({
      id: 'rt-' + r.id,
      main: r.deviceName || r.assetNo || '归还单 #' + r.id,
      meta: [r.assetNo, r.applyNo, r.conditionNote ? String(r.conditionNote).slice(0, 18) : ''].filter(Boolean).join(' · '),
      when: shortTime(r.registeredAt),
      status: '待确认',
      to: r.applyNo ? { path: '/device-returns', query: { q: r.applyNo } } : { path: '/device-returns' },
    }),
  },
  openRepair: {
    title: '报修待处理',
    hint: '报修即限制，修好才解除',
    to: { path: '/repair-reports', query: { status: 'REPORTED' } },
    empty: '没有待处理的报修',
    fetch: async () => (await listRepairReports({ page: 1, size: 5, status: 'REPORTED' })).data,
    row: repairRow,
  },
  lowStock: {
    title: '库存预警',
    hint: '低于阈值才预警，相等不预警',
    to: { path: '/consumables', query: { warningState: 'LOW' } },
    empty: '没有低于阈值的品目',
    fetch: async () => (await listConsumables({ page: 1, size: 5, warningState: 'LOW' })).data,
    row: (r) => ({
      id: 'cs-' + r.id,
      main: r.name,
      meta: [r.code, '库存 ' + r.stock + (r.unit || ''), '阈值 ' + r.warningThreshold].filter(Boolean).join(' · '),
      when: '',
      status: '预警',
      to: { path: '/consumables', query: { q: r.code } },
    }),
  },
  recentStock: {
    title: '最近库存流水',
    hint: '近 30 天；入库加、发放减，余额前后连续',
    to: { path: '/stock-records' },
    empty: '近 30 天没有库存变动',
    fetch: async () => {
      const w = windowOfDays(30)
      return (await listStockRecords({ page: 1, size: 5, startAt: w.startAt, endAt: w.endAt })).data
    },
    row: (r) => {
      const thing = r.consumable || {}
      const sign = Number(r.quantityDelta) > 0 ? '+' : ''
      return {
        id: 'sk-' + r.id,
        main: thing.name || '流水 #' + r.id,
        meta: [r.direction === 'IN' ? '入库' : '发放', sign + r.quantityDelta + (thing.unit || ''), r.stockBefore + ' → ' + r.stockAfter].join(' · '),
        when: shortTime(r.eventAt),
        status: r.direction === 'IN' ? '入库' : '发放',
        to: { path: '/stock-records', query: { q: thing.code || '' } },
      }
    },
  },
  recentInbound: {
    title: '最近入库',
    hint: '入库是库存增加的唯一入口',
    to: { path: '/inbound-orders' },
    empty: '还没有入库单',
    fetch: async () => (await listInboundOrders({ page: 1, size: 5 })).data,
    row: (r) => {
      const item = (r.items && r.items[0]) || {}
      const thing = item.consumable || {}
      return {
        id: 'in-' + r.id,
        main: thing.name || item.consumableNameSnapshot || r.orderNo,
        meta: [item.quantity !== undefined ? '× ' + item.quantity + (thing.unit || '') : '', r.orderNo, r.source].filter(Boolean).join(' · '),
        when: shortTime(r.eventAt),
        status: statusOf(r.status),
        to: { path: '/inbound-orders', query: { q: r.orderNo } },
      }
    },
  },
  recentLogs: {
    title: '最近业务留痕',
    hint: '近 14 天，只读',
    to: { path: '/history' },
    empty: '近 14 天没有留痕',
    fetch: async () => {
      const w = windowOfDays(14)
      return (await listBusinessLogs({ page: 1, size: 5, startAt: w.startAt, endAt: w.endAt })).data
    },
    row: (r) => ({
      id: 'lg-' + r.id,
      main: r.summary || r.action,
      meta: [r.actor && r.actor.name, actionOf(r.action)].filter(Boolean).join(' · '),
      when: shortTime(r.eventAt),
      status: '',
      to: { path: '/history' },
    }),
  },
  myApplies: {
    title: '我的设备申请',
    hint: '点名称看明细与审核意见',
    to: { path: '/device-applications' },
    empty: '还没有提交过设备申请',
    fetch: async () => (await listDeviceApplications({ page: 1, size: 5 })).data,
    row: (r) => deviceApplyRow(r, false),
  },
  myBorrows: {
    title: '我的借用',
    hint: '待确认的归还仍占用设备',
    to: { path: '/device-borrows' },
    empty: '当前没有借用记录',
    fetch: async () => (await listMyBorrows({ page: 1, size: 5 })).data,
    row: (r) => {
      const device = r.device || {}
      return {
        id: 'bw-' + r.id,
        main: device.deviceName || device.assetNo || '借用 #' + r.id,
        meta: [device.assetNo, r.applyNo, r.expectedReturnAt ? '应还 ' + shortTime(r.expectedReturnAt) : ''].filter(Boolean).join(' · '),
        when: shortTime(r.borrowedAt),
        status: statusOf(r.state),
        to: r.applyNo ? { path: '/device-borrows', query: { q: r.applyNo } } : { path: '/device-borrows' },
      }
    },
  },
  myConsumableApplies: {
    title: '我的耗材领用',
    hint: '提交不扣库，发放才扣库',
    to: { path: '/consumable-applications' },
    empty: '还没有提交过领用申请',
    fetch: async () => (await listConsumableApplications({ page: 1, size: 5 })).data,
    row: (r) => consumableApplyRow(r, false),
  },
  myRepairs: {
    title: '我的报修',
    hint: '结案后不可重报同一单',
    to: { path: '/repair-reports' },
    empty: '还没有报修记录',
    fetch: async () => (await listRepairReports({ page: 1, size: 5 })).data,
    row: repairRow,
  },
  myHistory: {
    title: '我最近的动作',
    hint: '最近 5 条；完整历史在「本人历史」',
    to: { path: '/history' },
    empty: '最近没有动作',
    fetch: async () => (await listMyRecords({ size: 5 })).data,
    row: (r) => ({
      id: 'mr-' + r.id,
      main: r.summary || r.action,
      meta: [actionOf(r.action), r.sourceLabelSnapshot].filter(Boolean).join(' · '),
      when: shortTime(r.eventAt),
      status: '',
      to: { path: '/history' },
    }),
  },
}

export function feedKeysForRole(role) {
  if (role === 'SYSTEM_ADMIN') {
    return ['recentLogs', 'myHistory']
  }
  if (role === 'ASSET_ADMIN') {
    return ['deviceApplyPending', 'consumableApplyPending', 'returnPending', 'openRepair', 'recentStock', 'recentLogs']
  }
  return ['myApplies', 'myBorrows', 'myConsumableApplies', 'myRepairs', 'myHistory']
}
