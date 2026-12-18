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
        <p class="banner" >
          管理人员账号、角色和实验室。已有业务记录的人员请使用停用功能。
        </p>
        <div class="cards">
          <MetricCard tone="teal" icon="user" label="有效人员数" data-test="home-card-users"
            test-id="home-user-count" :value="number('users')">
            <button v-if="failed('users')" class="link" data-test="home-retry-users" @click="load('users')">加载失败，重试</button>
          </MetricCard>
          <MetricCard tone="blue" icon="lab" label="有效实验室数" data-test="home-card-labs"
            test-id="home-lab-count" :value="number('labs')">
            <button v-if="failed('labs')" class="link" data-test="home-retry-labs" @click="load('labs')">加载失败，重试</button>
          </MetricCard>
        </div>
        <div class="actions">
          <router-link class="primary" to="/users" data-test="home-go-users">人员管理</router-link>
          <router-link class="primary" to="/labs" data-test="home-go-labs">实验室管理</router-link>
          <router-link class="secondary" to="/history" data-test="home-go-history">本人历史</router-link>
        </div>
      </template>

      <!-- 资产管理员首页（全校实验室设备、耗材、审核与台账） -->
      <template v-else-if="isAssetAdmin">
        <p class="banner" >
          管理全校实验室的设备与耗材。审核通过后，还需分别办理设备借出或耗材发放。
        </p>
        <div class="cards">
          <MetricCard tone="teal" icon="device" label="在册设备数" data-test="home-card-devices"
            test-id="home-device-count" :value="number('stats', 'deviceCount')" />
          <MetricCard tone="blue" icon="return" label="待确认归还件数"
            test-id="home-return-pending" :value="number('returns')">
            <button v-if="failed('returns')" class="link" data-test="home-retry-returns" @click="load('returns')">加载失败，重试</button>
          </MetricCard>
          <MetricCard tone="amber" icon="repair" label="未完成报修数"
            test-id="home-repair-open" :value="number('repairs')">
            <button v-if="failed('repairs')" class="link" data-test="home-retry-repairs" @click="load('repairs')">加载失败，重试</button>
          </MetricCard>
          <MetricCard tone="red" icon="stock" label="低库存品目数" data-test="home-card-low"
            test-id="home-low-count" :value="number('stats', 'warningItemCount')" />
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
          <MetricCard tone="blue" icon="device" label="待审核设备申请"
            test-id="home-pending-device" :value="number('stats', 'myPendingDeviceApplications')" />
          <MetricCard tone="blue" icon="return" label="借用中设备"
            test-id="home-my-borrowed" :value="number('borrows')">
            <span class="card__hint">含待确认归还</span>
            <button v-if="failed('borrows')" class="link" data-test="home-retry-borrows" @click="load('borrows')">加载失败，重试</button>
          </MetricCard>
          <MetricCard tone="amber" icon="stock" label="待办理耗材申请"
            test-id="home-pending-consumable" :value="number('stats', 'myPendingConsumableApplications')" />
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
        <div v-else class="table-scroll" tabindex="0">
        <table class="table" data-test="home-records-table">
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
        </div>
      </template>

      <template v-if="!isSystemAdmin">
        <h3 class="section">{{ lowSectionTitle }}</h3>
        <p v-if="failed('low')" class="banner banner--error" data-test="home-low-error">
          预警列表加载失败
          <button class="link" data-test="home-retry-low" @click="load('low')">重试</button>
        </p>
      <template v-else>
        <p class="summary" data-test="home-low-summary">
          共 <strong>{{ value('low', 'total', 0) }}</strong> 个品目
          <span class="muted">· 库存低于预警阈值的品目</span>
        </p>
        <div class="table-scroll" tabindex="0">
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
              <td class="low-stock" data-test="home-low-stock">{{ row.stock }}</td>
              <td>{{ row.warningThreshold }}</td>
            </tr>
            <tr v-if="!value('low', 'items', []).length">
              <td colspan="7" class="empty">暂无低库存预警</td>
            </tr>
          </tbody>
        </table>
        </div>
      </template>
      </template>

      <section class="dash" data-test="home-dash">
        <div class="dash__head">
          <h2 class="dash__title">最新动态</h2>
          <span class="dash__hint">各模块最近 5 条记录</span>
        </div>

        <div class="dash__grid">
          <ActivityFeed v-for="def in feedList" :key="def.key" :def="def" />
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import ActivityFeed from '../components/ActivityFeed.vue'
import MetricCard from '../components/MetricCard.vue'
import { errorTextOf } from '../api/errors'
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
    slot.error = errorTextOf(error)
    slot.data = null
  }
}

const feedList = computed(() => feedKeysForRole(role.value).map((key) => ({ key, ...HOME_FEEDS[key] })))

onMounted(() => {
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
.cards { display: grid; grid-auto-flow: column; grid-auto-columns: minmax(0, 1fr); gap: 14px; }
.low-stock { color: var(--err-text); font-weight: 650; }
@media (max-width: 980px) {
  .cards { grid-auto-flow: row; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .cards > :last-child:nth-child(3) { grid-column: 1 / -1; }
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
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 360px), 1fr));
  gap: 14px;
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

@media (max-width: 650px) {
  .actions { display: grid; grid-template-columns: 1fr 1fr; }
  .dash__head { flex-wrap: wrap; }
  .dash__hint { display: none; }
}
</style>