<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">{{ title }}</span>
        <span class="rolehint" data-test="home-role">{{ roleLabel }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice" data-test="home-scope-notice">{{ scopeNotice }}</p>

      <!-- P04 系统管理员首页 -->
      <template v-if="role === 'SYSTEM_ADMIN'">
        <div class="cards">
          <div class="card" data-test="home-card-users">
            <span class="card__label">有效人员数</span>
            <span class="card__value" data-test="home-user-count">{{ number('users') }}</span>
            <button v-if="failed('users')" class="link" data-test="home-retry-users" @click="load('users')">加载失败，重试</button>
          </div>
          <div class="card" data-test="home-card-labs">
            <span class="card__label">有效实验室数</span>
            <span class="card__value" data-test="home-lab-count">{{ number('labs') }}</span>
            <button v-if="failed('labs')" class="link" data-test="home-retry-labs" @click="load('labs')">加载失败，重试</button>
          </div>
          <div class="card" data-test="home-card-low">
            <span class="card__label">低库存品目数</span>
            <span class="card__value" data-test="home-low-count">{{ number('stats', 'warningItemCount') }}</span>
            <span class="card__hint">按品目条数，不混单位加总</span>
          </div>
        </div>
        <p class="actions">
          <router-link class="primary" to="/users" data-test="home-go-users">人员管理</router-link>
          <router-link class="primary" to="/labs" data-test="home-go-labs">实验室管理</router-link>
          <router-link class="primary" :to="{ path: '/consumables', query: { warningState: 'LOW' } }" data-test="home-go-warnings">查看库存预警</router-link>
          <router-link class="primary" to="/statistics/devices" data-test="home-go-stats">查看设备统计</router-link>
          <router-link class="primary" to="/history" data-test="home-go-history">本人管理历史</router-link>
        </p>
        <p class="scope">业务权限提示：全量只读，不办理资产</p>
      </template>

      <!-- P05 资产管理员首页 -->
      <template v-else-if="role === 'ASSET_ADMIN'">
        <div class="cards">
          <div class="card">
            <span class="card__label">负责实验室</span>
            <span class="card__value card__value--text" data-test="home-lab-name">{{ text('lab', 'name') }}</span>
            <button v-if="failed('lab')" class="link" data-test="home-retry-lab" @click="load('lab')">加载失败，重试</button>
          </div>
          <div class="card">
            <span class="card__label">待审核设备申请数</span>
            <span class="card__value" data-test="home-pending-device">{{ number('stats', 'myPendingDeviceApplications') }}</span>
          </div>
          <div class="card">
            <span class="card__label">待审核耗材申请数</span>
            <span class="card__value" data-test="home-pending-consumable">{{ number('stats', 'myPendingConsumableApplications') }}</span>
          </div>
          <div class="card">
            <span class="card__label">待确认归还件数</span>
            <span class="card__value" data-test="home-return-pending">{{ number('returns') }}</span>
            <button v-if="failed('returns')" class="link" data-test="home-retry-returns" @click="load('returns')">加载失败，重试</button>
          </div>
          <div class="card">
            <span class="card__label">未完成报修数</span>
            <span class="card__value" data-test="home-repair-open">{{ number('repairs') }}</span>
            <button v-if="failed('repairs')" class="link" data-test="home-retry-repairs" @click="load('repairs')">加载失败，重试</button>
          </div>
          <div class="card">
            <span class="card__label">低库存品目数</span>
            <span class="card__value" data-test="home-low-count">{{ number('stats', 'warningItemCount') }}</span>
          </div>
        </div>
        <p class="actions">
          <router-link class="primary" :to="{ path: '/device-applications', query: { reviewStatus: 'PENDING' } }" data-test="home-go-pending-device">设备待审核</router-link>
          <router-link class="primary" :to="{ path: '/consumable-applications', query: { reviewStatus: 'PENDING' } }" data-test="home-go-pending-consumable">耗材待审核</router-link>
          <router-link class="primary" :to="{ path: '/device-returns', query: { status: 'PENDING' } }" data-test="home-go-returns">归还待确认</router-link>
          <router-link class="primary" :to="{ path: '/repair-reports', query: { unfinished: '1' } }" data-test="home-go-repairs">报修处理</router-link>
          <router-link class="primary" :to="{ path: '/consumables', query: { warningState: 'LOW' } }" data-test="home-go-warnings">库存预警</router-link>
        </p>
      </template>

      <!-- P06 使用人员首页 -->
      <template v-else>
        <div class="cards">
          <div class="card">
            <span class="card__label">本人设备待审核</span>
            <span class="card__value" data-test="home-pending-device">{{ number('stats', 'myPendingDeviceApplications') }}</span>
          </div>
          <div class="card">
            <span class="card__label">本人有效借用件数</span>
            <span class="card__value" data-test="home-my-borrowed">{{ number('borrows') }}</span>
            <span class="card__hint">含归还待确认，不含待审与未借出</span>
            <button v-if="failed('borrows')" class="link" data-test="home-retry-borrows" @click="load('borrows')">加载失败，重试</button>
          </div>
          <div class="card">
            <span class="card__label">本人耗材待办理申请数</span>
            <span class="card__value" data-test="home-pending-consumable">{{ number('stats', 'myPendingConsumableApplications') }}</span>
          </div>
        </div>
        <p class="actions">
          <router-link class="primary" to="/devices" data-test="home-go-devices">浏览设备</router-link>
          <router-link class="primary" to="/consumables" data-test="home-go-consumables">浏览耗材</router-link>
          <router-link class="primary" to="/device-borrows" data-test="home-go-borrows">我的借用</router-link>
          <router-link class="primary" to="/history" data-test="home-go-history">本人历史</router-link>
        </p>

        <h3 class="section">本人最近记录</h3>
        <p v-if="failed('records')" class="banner banner--error" data-test="home-records-error">
          最近记录加载失败
          <button class="link" data-test="home-retry-records" @click="load('records')">重试</button>
        </p>
        <table v-else class="table" data-test="home-records-table">
          <thead>
            <tr>
              <th>业务对象</th>
              <th>源单号</th>
              <th>状态</th>
              <th>时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(record, index) in value('records', 'items', [])" :key="record.eventId" :data-test="'home-record-row-' + index">
              <td>{{ record.recordType }}</td>
              <td>{{ record.documentNo || record.sourceLabelSnapshot || '—' }}</td>
              <td>{{ record.displayState || '—' }}</td>
              <td>{{ shortTime(record.eventAt) }}</td>
            </tr>
            <tr v-if="!value('records', 'items', []).length">
              <td colspan="4" class="empty">暂无本人记录</td>
            </tr>
          </tbody>
        </table>
      </template>

      <h3 class="section">{{ lowSectionTitle }}</h3>
      <p v-if="failed('low')" class="banner banner--error" data-test="home-low-error">
        预警列表加载失败
        <button class="link" data-test="home-retry-low" @click="load('low')">重试</button>
      </p>
      <template v-else>
        <p class="summary" data-test="home-low-summary">
          低于阈值 <strong>{{ value('low', 'page', null) ? value('low', 'total', 0) : 0 }}</strong> 个品目
          <span class="muted">· 口径：库存 &lt; 阈值；阈值 0 永不预警</span>
        </p>
        <table class="table" data-test="home-low-table">
          <thead>
            <tr>
              <th>实验室</th>
              <th>编号</th>
              <th>名称</th>
              <th>规格</th>
              <th>单位</th>
              <th>库存</th>
              <th>阈值</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in value('low', 'items', [])" :key="row.id" :data-test="'home-low-row-' + row.code">
              <td>{{ row.labName || '—' }}</td>
              <td>{{ row.code }}</td>
              <td>{{ row.name }}</td>
              <td>{{ row.specification || '—' }}</td>
              <td>{{ row.unit }}</td>
              <td data-test="home-low-stock">{{ row.stock }}</td>
              <td>{{ row.warningThreshold }}</td>
            </tr>
            <tr v-if="!value('low', 'items', []).length">
              <td colspan="7" class="empty">暂无低库存预警</td>
            </tr>
          </tbody>
        </table>
      </template>

      <section class="dash" data-test="home-dash">
        <div class="dash__head">
          <h2 class="dash__title">最新动态</h2>
          <span class="dash__hint">每个模块只取最近 5 条；点单号/名称进对应页面，点「全部」看完整列表</span>
        </div>

        <div class="dash__grid">
          <article v-for="def in feedList" :key="def.key" class="feed" :data-test="'feed-' + def.key">
            <header class="feed__head">
              <div class="feed__headline">
                <span class="feed__title">{{ def.title }}</span>
                <span class="feed__hint">{{ def.hint }}</span>
              </div>
              <router-link class="feed__more" :to="def.to" :data-test="'feed-more-' + def.key">全部</router-link>
            </header>

            <div class="feed__body">
              <p v-if="feedOf(def.key).state === 'loading'" class="feed__empty">加载中…</p>
              <p v-else-if="feedOf(def.key).state === 'failed'" class="feed__empty feed__empty--error">
                {{ feedOf(def.key).error }}
                <button class="link" :data-test="'feed-retry-' + def.key" @click="loadFeed(def.key)">重试</button>
              </p>
              <p v-else-if="!feedOf(def.key).items.length" class="feed__empty" :data-test="'feed-empty-' + def.key">{{ def.empty }}</p>
              <ul v-else class="feed__list">
                <li v-for="row in feedOf(def.key).items" :key="row.id" class="feed__row" :data-test="'feed-row-' + def.key">
                  <router-link class="feed__main" :to="row.to" v-text="row.main"></router-link>
                  <span class="feed__meta" v-text="row.meta"></span>
                  <span class="feed__when" v-text="row.when"></span>
                  <span v-if="row.status" class="feed__tag" v-text="row.status"></span>
                </li>
              </ul>
            </div>
          </article>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive } from 'vue'
import { session } from '../stores/session'
import { listDeviceApplications } from '../api/deviceApplications'
import { listConsumableApplications } from '../api/consumableApplications'
import { listDeviceReturns } from '../api/deviceReturns'
import { listRepairReports } from '../api/repairs'
import { listInboundOrders } from '../api/inbound'
import { listConsumables } from '../api/consumables'
import { listStockRecords } from '../api/stockRecords'
import { listMyBorrows } from '../api/borrows'
import {
  countEnabledLabs,
  countEnabledUsers,
  countMyBorrows,
  countOpenRepairs,
  countPendingReturns,
  countProcessingRepairs,
  getHomeStats,
  listLowItems,
  listBusinessLogs,
  listMyLab,
  listMyRecords,
} from '../api/home'

const role = computed(() => (session.user && session.user.role) || '')
const roleLabel = computed(() => {
  if (role.value === 'SYSTEM_ADMIN') return '系统管理员'
  if (role.value === 'ASSET_ADMIN') return '资产管理员'
  return '使用人员'
})
const title = computed(() => {
  if (role.value === 'SYSTEM_ADMIN') return '系统管理员首页（P04）'
  if (role.value === 'ASSET_ADMIN') return '资产管理员首页（P05）'
  return '使用人员首页（P06）'
})
const scopeNotice = computed(() => {
  if (role.value === 'SYSTEM_ADMIN') return '全校管理与全量业务只读；不提供审核、借出、发放办理卡片。'
  if (role.value === 'ASSET_ADMIN') return '只负责本实验室；分类型号菜单为全局维护例外。实验室停用时新业务禁用，归还与维修可继续。'
  return '本人进度与全校有效实验室公开库存预警；这里不会出现他人的申请。'
})
const lowSectionTitle = computed(() => {
  if (role.value === 'SYSTEM_ADMIN') return '库存预警列表'
  if (role.value === 'ASSET_ADMIN') return '本实验室库存预警'
  return '全校有效实验室库存预警'
})

// 每个区块各自加载：失败就显示重试，绝不用 0 冒充结果
const blocks = reactive({})

function bucket(key) {
  if (!blocks[key]) {
    blocks[key] = { state: 'idle', data: null, error: '' }
  }
  return blocks[key]
}

function failed(key) {
  return bucket(key).state === 'failed'
}

function value(key, field, fallback = null) {
  const data = bucket(key).data
  if (data === null || data === undefined) return fallback
  const found = data[field]
  return found === undefined || found === null ? fallback : found
}

function text(key, field) {
  if (failed(key)) return '加载失败'
  const found = value(key, field, null)
  return found === null ? '—' : found
}

function number(key, field) {
  if (failed(key)) return '—'
  const found = field ? value(key, field, null) : value(key, 'total', null)
  return found === null ? '—' : found
}

async function load(key) {
  const slot = bucket(key)
  slot.state = 'loading'
  slot.error = ''
  try {
    if (key === 'users') slot.data = (await countEnabledUsers()).data
    else if (key === 'labs') slot.data = (await countEnabledLabs()).data
    else if (key === 'returns') slot.data = (await countPendingReturns()).data
    else if (key === 'repairs') {
      const reported = (await countOpenRepairs()).data.total || 0
      const processing = (await countProcessingRepairs()).data.total || 0
      slot.data = { total: reported + processing }
    } else if (key === 'borrows') {
      const borrowed = (await countMyBorrows('BORROWED')).data.total || 0
      const waiting = (await countMyBorrows('RETURN_PENDING')).data.total || 0
      slot.data = { total: borrowed + waiting }
    } else if (key === 'lab') {
      const page = (await listMyLab()).data
      slot.data = (page.items && page.items[0]) || {}
    } else if (key === 'records') slot.data = (await listMyRecords({ size: 5 })).data
    else if (key === 'stats') slot.data = (await getHomeStats()).data
    else if (key === 'low') slot.data = (await listLowItems(10)).data
    slot.state = 'ready'
  } catch (error) {
    slot.state = 'failed'
    slot.error = error.message || '加载失败'
    slot.data = null
  }
}

function shortTime(raw) {
  if (!raw) return '—'
  const date = new Date(raw)
  if (Number.isNaN(date.getTime())) return raw
  const pad = (n) => String(n).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}


// ---- 首页「最新动态」：每个模块只取最近 5 条，点标题直达该条详情 ----
const STATUS_LABELS = {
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

// 留痕里的动作码翻成人话，避免首页出现 CONSUMABLE_APPLY_SUB... 这种截断
const ACTION_LABELS = {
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

function actionOf(code) {
  if (!code) return ''
  return ACTION_LABELS[code] || code
}

function statusOf(value) {
  if (!value) return ''
  return STATUS_LABELS[value] || value
}

function windowOfDays(days) {
  const end = new Date()
  const start = new Date(end.getTime() - days * 24 * 3600 * 1000)
  return { startAt: start.toISOString(), endAt: end.toISOString() }
}

const FEEDS = {
  deviceApplyPending: {
    title: '待审核设备申请',
    hint: '通过 / 驳回都在申请页办理',
    to: { path: '/device-applications', query: { reviewStatus: 'PENDING' } },
    empty: '没有待审核的设备申请',
    fetch: async () => (await listDeviceApplications({ page: 1, size: 5, reviewStatus: 'PENDING' })).data,
    row: (r) => ({
      id: 'da-' + r.id,
      main: r.applyNo,
      meta: [r.applicant && r.applicant.name, r.labNameSnapshot, (r.itemCount || (r.items || []).length) + ' 件'].filter(Boolean).join(' · '),
      when: shortTime(r.submittedAt),
      status: statusOf(r.progress || 'PENDING'),
      to: { path: '/device-applications', query: { q: r.applyNo } },
    }),
  },
  consumableApplyPending: {
    title: '待审核耗材领用',
    hint: '同一时刻只审一单',
    to: { path: '/consumable-applications', query: { reviewStatus: 'PENDING' } },
    empty: '没有待审核的领用申请',
    fetch: async () => (await listConsumableApplications({ page: 1, size: 5, reviewStatus: 'PENDING' })).data,
    row: (r) => {
      const item = (r.items && r.items[0]) || {}
      const thing = item.consumable || {}
      return {
        id: 'ca-' + r.id,
        main: r.applyNo,
        meta: [r.applicant && r.applicant.name, thing.name, item.appliedQuantity !== undefined ? item.appliedQuantity + (thing.unit || '') : ''].filter(Boolean).join(' · '),
        when: shortTime(r.submittedAt),
        status: statusOf(r.progress || 'PENDING'),
        to: { path: '/consumable-applications', query: { q: r.applyNo } },
      }
    },
  },
  returnPending: {
    title: '待确认归还',
    hint: '确认前设备仍占用',
    to: { path: '/device-returns', query: { status: 'PENDING' } },
    empty: '没有待确认的归还',
    fetch: async () => (await listDeviceReturns({ page: 1, size: 5, status: 'PENDING' })).data,
    row: (r) => ({
      id: 'rt-' + r.id,
      main: r.assetNo || r.deviceName || '归还单 #' + r.id,
      meta: [r.applyNo, r.conditionNote ? String(r.conditionNote).slice(0, 20) : '无损坏描述'].filter(Boolean).join(' · '),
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
    row: (r) => ({
      id: 'rp-' + r.id,
      main: r.reportNo,
      meta: [r.deviceNameSnapshot, String(r.faultDescription || '').slice(0, 24)].filter(Boolean).join(' · '),
      when: shortTime(r.reportedAt),
      status: statusOf(r.status),
      to: { path: '/repair-reports', query: { q: r.reportNo } },
    }),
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
      const window = windowOfDays(30)
      return (await listStockRecords({ page: 1, size: 5, startAt: window.startAt, endAt: window.endAt })).data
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
        main: r.orderNo,
        meta: [thing.name, item.quantity !== undefined ? '× ' + item.quantity : '', r.source].filter(Boolean).join(' · '),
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
      const window = windowOfDays(14)
      return (await listBusinessLogs({ page: 1, size: 5, startAt: window.startAt, endAt: window.endAt })).data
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
    hint: '点单号看明细与审核意见',
    to: { path: '/device-applications' },
    empty: '还没有提交过设备申请',
    fetch: async () => (await listDeviceApplications({ page: 1, size: 5 })).data,
    row: (r) => ({
      id: 'da-' + r.id,
      main: r.applyNo,
      meta: [r.labNameSnapshot, (r.itemCount || (r.items || []).length) + ' 件', r.purpose].filter(Boolean).join(' · '),
      when: shortTime(r.submittedAt),
      status: statusOf(r.progress),
      to: { path: '/device-applications', query: { q: r.applyNo } },
    }),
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
        main: device.assetNo || device.deviceName || '借用 #' + r.id,
        meta: [r.applyNo, r.expectedReturnAt ? '应还 ' + shortTime(r.expectedReturnAt) : ''].filter(Boolean).join(' · '),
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
    row: (r) => {
      const item = (r.items && r.items[0]) || {}
      const thing = item.consumable || {}
      return {
        id: 'ca-' + r.id,
        main: r.applyNo,
        meta: [thing.name, item.appliedQuantity !== undefined ? item.appliedQuantity + (thing.unit || '') : ''].filter(Boolean).join(' · '),
        when: shortTime(r.submittedAt),
        status: statusOf(r.progress),
        to: { path: '/consumable-applications', query: { q: r.applyNo } },
      }
    },
  },
  myRepairs: {
    title: '我的报修',
    hint: '结案后不可重报同一单',
    to: { path: '/repair-reports' },
    empty: '还没有报修记录',
    fetch: async () => (await listRepairReports({ page: 1, size: 5 })).data,
    row: (r) => ({
      id: 'rp-' + r.id,
      main: r.reportNo,
      meta: [r.deviceNameSnapshot, String(r.faultDescription || '').slice(0, 24)].filter(Boolean).join(' · '),
      when: shortTime(r.reportedAt),
      status: statusOf(r.status),
      to: { path: '/repair-reports', query: { q: r.reportNo } },
    }),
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

const FEED_KEYS = computed(() => {
  if (role.value === 'SYSTEM_ADMIN') {
    return ['deviceApplyPending', 'consumableApplyPending', 'returnPending', 'openRepair', 'recentStock', 'recentLogs']
  }
  if (role.value === 'ASSET_ADMIN') {
    return ['deviceApplyPending', 'consumableApplyPending', 'returnPending', 'openRepair', 'recentStock', 'recentInbound']
  }
  return ['myApplies', 'myBorrows', 'myConsumableApplies', 'myRepairs', 'myHistory']
})

const feedList = computed(() => FEED_KEYS.value.map((key) => ({ key, ...FEEDS[key] })))

const feeds = reactive({})

async function loadFeed(key) {
  const def = FEEDS[key]
  if (!def) return
  if (!feeds[key]) feeds[key] = { state: 'idle', items: [], total: 0, error: '' }
  const slot = feeds[key]
  slot.state = 'loading'
  slot.error = ''
  try {
    const page = await def.fetch()
    const rows = (page && page.items) || []
    slot.items = rows.slice(0, 5).map(def.row)
    slot.total = (page && page.total) || rows.length
    slot.state = 'ready'
  } catch (error) {
    slot.state = 'failed'
    slot.error = error.message || '加载失败'
    slot.items = []
  }
}

function feedOf(key) {
  return feeds[key] || { state: 'idle', items: [], total: 0, error: '' }
}

onMountedFeeds()
function onMountedFeeds() {
  FEED_KEYS.value.forEach((key) => {
    loadFeed(key)
  })
}

onMounted(() => {
  load('stats')
  load('low')
  if (role.value === 'SYSTEM_ADMIN') {
    load('users')
    load('labs')
  } else if (role.value === 'ASSET_ADMIN') {
    load('lab')
    load('returns')
    load('repairs')
  } else {
    load('borrows')
    load('records')
  }
})
</script>

<style scoped>
.frame { min-height: 100vh; display: flex; flex-direction: column; background: #fff; color: var(--accent, #353841); }
.topbar { display: flex; align-items: center; justify-content: space-between; padding: 14px 22px; border-bottom: 1px solid var(--line, #e8ebf0); }
.topbar__left { display: flex; align-items: center; gap: 14px; }
.back { color: var(--muted, #606978); text-decoration: none; font-size: 13px; }
.topbar__title { font-weight: 600; font-size: 15px; }
.rolehint { font-size: 12px; color: var(--muted, #606978); }
.content { padding: 20px 22px 40px; max-width: 1080px; }
.notice { margin: 0 0 18px; padding: 10px 14px; background: var(--tint, #f0f0f2); border-radius: var(--radius, 2px); font-size: 13px; line-height: 1.6; color: var(--muted, #606978); }
.cards { display: grid; grid-template-columns: repeat(auto-fit, minmax(200px, 1fr)); gap: 12px; margin-bottom: 16px; }
.card { border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); padding: 14px 16px; display: flex; flex-direction: column; gap: 6px; }
.card__label { font-size: 12px; color: var(--muted, #606978); }
.card__value { font-size: 26px; font-weight: 600; }
.card__value--text { font-size: 17px; }
.card__hint { font-size: 11px; color: var(--muted, #606978); }
.actions { display: flex; flex-wrap: wrap; gap: 10px; margin: 4px 0 18px; }
.primary { display: inline-block; padding: 6px 14px; border: 1px solid var(--accent, #353841); border-radius: var(--radius, 2px); background: var(--accent, #353841); color: #fff; font-size: 13px; text-decoration: none; }
.scope { font-size: 12px; color: var(--muted, #606978); margin: 0 0 12px; }
.section { font-size: 14px; margin: 22px 0 10px; }
.summary { font-size: 13px; margin: 0 0 10px; color: var(--muted, #606978); }
.muted { color: var(--muted, #606978); }
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th, .table td { border-bottom: 1px solid var(--line, #e8ebf0); padding: 8px 10px; text-align: left; }
.table th { background: var(--tint, #f0f0f2); font-weight: 600; font-size: 12px; }
.empty { color: var(--muted, #606978); text-align: center; padding: 16px 0; }
.banner--error { padding: 8px 12px; background: #fdf1f1; border: 1px solid #f2c9c9; border-radius: var(--radius, 2px); font-size: 12px; color: #8a3232; }
.link { border: none; background: none; color: #8a3232; text-decoration: underline; cursor: pointer; font-size: 12px; padding: 0 4px; }

.dash {
  display: grid;
  gap: 12px;
}

.dash__head {
  display: flex;
  align-items: baseline;
  gap: 12px;
  flex-wrap: wrap;
}

.dash__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: #1d2129;
}

.dash__hint {
  font-size: 12px;
  color: var(--muted);
}

.dash__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(430px, 1fr));
  gap: 12px;
}

.feed {
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid var(--line);
  border-radius: var(--radius);
}

.feed__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-bottom: 1px solid var(--line);
}

.feed__headline {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.feed__title {
  font-size: 13px;
  font-weight: 600;
  color: #1d2129;
}

.feed__hint {
  font-size: 11px;
  color: var(--muted);
}

.feed__more {
  flex: 0 0 auto;
  font-size: 12px;
  color: var(--accent);
  text-decoration: none;
  border-bottom: 1px solid var(--line);
}

.feed__body {
  padding: 4px 0;
}

.feed__empty {
  margin: 0;
  padding: 14px 12px;
  font-size: 12px;
  color: var(--muted);
}

.feed__empty--error {
  color: #b42318;
}

.feed__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.feed__row {
  display: grid;
  grid-template-columns: minmax(120px, 1fr) minmax(0, 1.6fr) auto auto;
  align-items: center;
  gap: 10px;
  padding: 7px 12px;
  border-bottom: 1px solid #f4f6f8;
}

.feed__row:last-child {
  border-bottom: 0;
}

.feed__main {
  font-size: 13px;
  color: #1d2129;
  text-decoration: none;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.feed__main:hover {
  text-decoration: underline;
}

.feed__meta {
  font-size: 12px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.feed__when {
  font-size: 11px;
  color: var(--muted);
  white-space: nowrap;
}

.feed__tag {
  padding: 1px 8px;
  font-size: 11px;
  color: #33503a;
  background: #eef5f0;
  border: 1px solid #d8e6dd;
  border-radius: 999px;
  white-space: nowrap;
}
</style>