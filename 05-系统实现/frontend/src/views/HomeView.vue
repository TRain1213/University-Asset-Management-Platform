<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">{{ title }}</span>
        <span class="rolehint" data-test="home-role">{{ roleLabel }}</span>
      </div>
    </div>

    <div class="content">
      <!-- 系统管理员首页（账号、角色与实验室基础数据管理） -->
      <template v-if="isSystemAdmin">
        <p class="banner" style="margin-bottom: 16px;">
          管理人员账号、角色和实验室。已有业务记录的人员请使用停用功能。
        </p>
        <div class="cards">
          <div class="card card--teal" data-test="home-card-users">
            <span class="card__label">有效人员数</span>
            <span class="card__value" data-test="home-user-count">{{ number('users') }}</span>
            <button v-if="failed('users')" class="link" data-test="home-retry-users" @click="load('users')">加载失败，重试</button>
          </div>
          <div class="card card--blue" data-test="home-card-labs">
            <span class="card__label">有效实验室数</span>
            <span class="card__value" data-test="home-lab-count">{{ number('labs') }}</span>
            <button v-if="failed('labs')" class="link" data-test="home-retry-labs" @click="load('labs')">加载失败，重试</button>
          </div>
        </div>
        <div class="actions">
          <router-link class="primary" to="/users" data-test="home-go-users">人员管理</router-link>
          <router-link class="primary" to="/labs" data-test="home-go-labs">实验室管理</router-link>
          <router-link class="secondary" to="/history" data-test="home-go-history">本人历史</router-link>
        </div>
      </template>

      <!-- 资产管理员首页（全校实验室设备、耗材、审核与台账） -->
      <template v-else-if="isAssetAdmin">
        <p class="banner" style="margin-bottom: 16px;">
          管理全校实验室的设备与耗材。审核通过后，还需分别办理设备借出或耗材发放。
        </p>
        <div class="cards">
          <div class="card card--teal" data-test="home-card-devices">
            <span class="card__label">在册设备数</span>
            <span class="card__value" data-test="home-device-count">{{ number('stats', 'deviceCount') }}</span>
          </div>
          <div class="card card--amber">
            <span class="card__label">待确认归还件数</span>
            <span class="card__value" data-test="home-return-pending">{{ number('returns') }}</span>
            <button v-if="failed('returns')" class="link" data-test="home-retry-returns" @click="load('returns')">加载失败，重试</button>
          </div>
          <div class="card card--amber">
            <span class="card__label">未完成报修数</span>
            <span class="card__value" data-test="home-repair-open">{{ number('repairs') }}</span>
            <button v-if="failed('repairs')" class="link" data-test="home-retry-repairs" @click="load('repairs')">加载失败，重试</button>
          </div>
          <div class="card card--red" data-test="home-card-low">
            <span class="card__label">低库存品目数</span>
            <span class="card__value" data-test="home-low-count">{{ number('stats', 'warningItemCount') }}</span>
          </div>
        </div>
        <div class="actions">
          <router-link class="primary" :to="{ path: '/device-applications', query: { reviewStatus: 'PENDING' } }" data-test="home-go-pending-device">设备待审核</router-link>
          <router-link class="primary" :to="{ path: '/consumable-applications', query: { reviewStatus: 'PENDING' } }" data-test="home-go-pending-consumable">耗材待审核</router-link>
          <router-link class="secondary" :to="{ path: '/device-returns', query: { status: 'PENDING' } }" data-test="home-go-returns">归还待确认</router-link>
          <router-link class="secondary" :to="{ path: '/repair-reports', query: { unfinished: '1' } }" data-test="home-go-repairs">报修处理</router-link>
          <router-link class="secondary" :to="{ path: '/consumables', query: { warningState: 'LOW' } }" data-test="home-go-warnings">查看库存预警</router-link>
          <router-link class="secondary" to="/statistics/devices" data-test="home-go-stats">查看设备统计</router-link>
        </div>
      </template>

      <!-- 使用人员首页 -->
      <template v-else>
        <div class="cards">
          <div class="card card--blue">
            <span class="card__label">本人设备待审核</span>
            <span class="card__value" data-test="home-pending-device">{{ number('stats', 'myPendingDeviceApplications') }}</span>
          </div>
          <div class="card card--teal">
            <span class="card__label">本人有效借用件数</span>
            <span class="card__value" data-test="home-my-borrowed">{{ number('borrows') }}</span>
            <span class="card__hint">含归还待确认，不含待审与未借出</span>
            <button v-if="failed('borrows')" class="link" data-test="home-retry-borrows" @click="load('borrows')">加载失败，重试</button>
          </div>
          <div class="card card--amber">
            <span class="card__label">本人耗材待办理申请数</span>
            <span class="card__value" data-test="home-pending-consumable">{{ number('stats', 'myPendingConsumableApplications') }}</span>
          </div>
        </div>
        <div class="actions">
          <router-link class="primary" to="/devices" data-test="home-go-devices">浏览设备</router-link>
          <router-link class="primary" to="/consumables" data-test="home-go-consumables">浏览耗材</router-link>
          <router-link class="secondary" to="/device-borrows" data-test="home-go-borrows">我的借用</router-link>
          <router-link class="secondary" to="/history" data-test="home-go-history">本人历史</router-link>
        </div>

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
              <td>{{ recordTypeText(record.recordType) }}</td>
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

      <template v-if="!isSystemAdmin">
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
import { shortTimeDash as shortTime } from '../utils/format'
import { HOME_FEEDS, feedKeysForRole } from '../utils/homeFeeds'
import {
  countEnabledLabs,
  countEnabledUsers,
  countMyBorrows,
  countOpenRepairs,
  countPendingReturns,
  countProcessingRepairs,
  getHomeStats,
  listLowItems,
  listMyLab,
  listMyRecords,
} from '../api/home'
import { recordTypeText } from '../utils/format'

const role = computed(() => (session.user && session.user.role) || '')
const isSystemAdmin = computed(() => role.value === 'SYSTEM_ADMIN')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const roleLabel = computed(() =>
  isSystemAdmin.value ? '系统管理员' : isAssetAdmin.value ? '资产管理员' : '使用人员',
)
const title = computed(() =>
  isSystemAdmin.value ? '系统管理员首页' : isAssetAdmin.value ? '资产管理员首页' : '使用人员首页',
)
const lowSectionTitle = computed(() => (isAssetAdmin.value ? '库存预警列表' : '全校有效实验室库存预警'))

// 每个区块各自加载：失败就显示重试，绝不用 0 冒充结果
const blocks = reactive({})
const bucket = (key) => (blocks[key] ||= { state: 'idle', data: null, error: '' })
const failed = (key) => bucket(key).state === 'failed'

function value(key, field, fallback = null) {
  const data = bucket(key).data
  const found = data == null ? null : data[field]
  return found == null ? fallback : found
}

const text = (key, field) => (failed(key) ? '加载失败' : (value(key, field, null) ?? '—'))
const number = (key, field) => (failed(key) ? '—' : ((field ? value(key, field, null) : value(key, 'total', null)) ?? '—'))

async function load(key) {
  const slot = bucket(key)
  slot.state = 'loading'
  slot.error = ''
  try {
    if (key === 'users') slot.data = (await countEnabledUsers()).data
    else if (key === 'labs') slot.data = (await countEnabledLabs()).data
    else if (key === 'returns') slot.data = (await countPendingReturns()).data
    else if (key === 'repairs') {
      const [r, p] = await Promise.all([countOpenRepairs(), countProcessingRepairs()])
      slot.data = { total: (r.data.total || 0) + (p.data.total || 0) }
    } else if (key === 'borrows') {
      const [b, w] = await Promise.all([countMyBorrows('BORROWED'), countMyBorrows('RETURN_PENDING')])
      slot.data = { total: (b.data.total || 0) + (w.data.total || 0) }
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

const feedList = computed(() => feedKeysForRole(role.value).map((key) => ({ key, ...HOME_FEEDS[key] })))
const feeds = reactive({})

async function loadFeed(key) {
  const def = HOME_FEEDS[key]
  if (!def) return
  const slot = (feeds[key] ||= { state: 'idle', items: [], total: 0, error: '' })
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

const feedOf = (key) => feeds[key] || { state: 'idle', items: [], total: 0, error: '' }

onMounted(() => {
  feedKeysForRole(role.value).forEach(loadFeed)
  if (isSystemAdmin.value) {
    load('users')
    load('labs')
  } else if (isAssetAdmin.value) {
    load('stats')
    load('low')
    load('returns')
    load('repairs')
  } else {
    load('stats')
    load('low')
    load('borrows')
    load('records')
  }
})
</script>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(210px, 1fr));
  gap: 14px;
}

.card {
  position: relative;
  background: var(--surface);
  border: 1px solid var(--line);
  border-top: 3px solid var(--accent);
  border-radius: var(--radius);
  box-shadow: var(--shadow-xs);
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition: box-shadow 0.15s ease, transform 0.15s ease;
}

.card:hover {
  box-shadow: var(--shadow-sm);
}

.card--teal { border-top-color: #0f766e; }
.card--blue { border-top-color: #2563eb; }
.card--amber { border-top-color: #d97706; }
.card--red { border-top-color: #dc2626; }

.card__label {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--muted);
}

.card__value {
  font-size: 28px;
  font-weight: 700;
  line-height: 1.2;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}

.card__value--text {
  font-size: 18px;
  font-weight: 600;
  padding-top: 4px;
}

.card__hint {
  font-size: 11.5px;
  color: var(--muted);
}

.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin: 0;
}

.scope {
  font-size: 12.5px;
  color: var(--muted);
  margin: 0;
}

.section {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
  margin: 8px 0 0;
}

.dash {
  display: grid;
  gap: 12px;
  margin-top: 6px;
}

.dash__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.dash__title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--ink);
}

.dash__hint {
  font-size: 12px;
  color: var(--muted);
}

.dash__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(360px, 1fr));
  gap: 14px;
}

.feed {
  display: flex;
  flex-direction: column;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: var(--shadow-xs);
  overflow: hidden;
}

.feed__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  background: var(--surface-alt);
  border-bottom: 1px solid var(--line);
}

.feed__headline {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.feed__title {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}

.feed__hint {
  font-size: 11.5px;
  color: var(--muted);
}

.feed__more {
  flex: 0 0 auto;
  font-size: 12px;
  font-weight: 500;
  color: var(--accent);
  text-decoration: none;
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  background: var(--accent-soft);
}

.feed__more:hover {
  background: var(--accent-border);
}

.feed__body {
  padding: 4px 0;
}

.feed__empty {
  margin: 0;
  padding: 18px 14px;
  font-size: 12.5px;
  color: var(--muted);
  text-align: center;
}

.feed__empty--error {
  color: var(--err-text);
}

.feed__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.feed__row {
  display: grid;
  grid-template-columns: minmax(110px, 1fr) minmax(0, 1.5fr) auto auto;
  align-items: center;
  gap: 10px;
  padding: 9px 14px;
  border-bottom: 1px solid var(--line);
  transition: background-color 0.12s ease;
}

.feed__row:last-child {
  border-bottom: 0;
}

.feed__row:hover {
  background: var(--surface-alt);
}

.feed__main {
  font-size: 13px;
  font-weight: 500;
  color: var(--accent);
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
  font-size: 11.5px;
  color: var(--muted);
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.feed__tag {
  padding: 1px 8px;
  font-size: 11px;
  font-weight: 500;
  color: var(--ok-text);
  background: var(--ok-bg);
  border: 1px solid var(--ok-border);
  border-radius: 999px;
  white-space: nowrap;
}
/* ---- 质感优化：指标突出与区块层次 ---- */
.cards {
  gap: 16px;
}

.card {
  border-top: 1px solid var(--line);
  box-shadow: none;
  padding: 18px 20px 16px;
  gap: 8px;
}

.card::before {
  content: "";
  position: absolute;
  left: 20px;
  top: 0;
  width: 24px;
  height: 2px;
  border-radius: 0 0 2px 2px;
  background: var(--accent);
}

.card--blue::before { background: #2563eb; }
.card--amber::before { background: #d97706; }
.card--red::before { background: #dc2626; }

.card:hover {
  border-color: var(--line-strong);
  box-shadow: none;
}

.card__label {
  font-size: 12.5px;
  color: var(--muted);
}

.card__value {
  font-size: 30px;
  font-weight: 600;
  line-height: 1.15;
  letter-spacing: -0.02em;
}

.card__hint {
  margin-top: -2px;
}

.actions {
  gap: 8px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--line);
}

.section,
.dash__title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 6px 0 -6px;
  font-size: 14px;
  font-weight: 600;
}

.section::before,
.dash__title::before {
  content: "";
  width: 3px;
  height: 13px;
  border-radius: 2px;
  background: var(--accent);
}

.dash {
  gap: 14px;
  margin-top: 8px;
}

.dash__title {
  margin: 0;
}

.dash__grid {
  gap: 16px;
}

.feed {
  box-shadow: none;
}

.feed__head {
  background: var(--surface);
  padding: 12px 16px;
}

.feed__row {
  padding: 10px 16px;
  border-bottom-color: #edf1f5;
}

.feed__more {
  background: transparent;
}

.feed__more:hover {
  background: var(--accent-soft);
}
</style>