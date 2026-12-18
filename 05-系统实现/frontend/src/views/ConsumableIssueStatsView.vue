<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">耗材实际领用统计</span>
        <span class="rolehint" data-test="stats-issue-role-hint">{{ scopeHint }}</span>
      </div>
    </div>

    <div class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="stats-issue-filter-lab">
            <option value="">全部（按我的范围）</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          耗材类别
          <select v-model="filters.categoryId" data-test="stats-issue-filter-category">
            <option value="">全部</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
          </select>
        </label>
        <label class="filters__field">
          品目编号（精确）
          <input v-model.trim="filters.q" data-test="stats-issue-filter-q" placeholder="如 HC-0001" />
        </label>
        <label class="filters__field">
          开始
          <input v-model="filters.startAt" type="datetime-local" data-test="stats-issue-start" />
        </label>
        <label class="filters__field">
          结束
          <input v-model="filters.endAt" type="datetime-local" data-test="stats-issue-end" />
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="stats-issue-submit">统计</button>
          <button class="secondary" type="button" data-test="stats-issue-reset" @click="resetFilters">重置</button>
          <button class="secondary" type="button" data-test="stats-issue-today" @click="thisMonth">本月</button>
        </div>
      </form>

      <p v-if="rangeHint" class="hint" data-test="stats-issue-range-hint">{{ rangeHint }}</p>

      <p v-if="errorText" class="banner banner--error" data-test="stats-issue-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>

      <div class="summary" data-test="stats-issue-summary">
        共 <strong data-test="stats-issue-rows">{{ rows.length }}</strong> 个品目
        · 发放明细 <strong data-test="stats-issue-detail-rows">{{ detailRowSum }}</strong> 条
        <span class="muted">· 口径：{{ rangeText }}</span>
      </div>

      <div v-if="rows.length" class="chart" data-test="stats-issue-chart">
        <p class="muted">前 8 个品目，条形长度仅在同一单位内比较</p>
        <div v-for="row in rows.slice(0, 8)" :key="'bar-' + row.consumableId" class="chart__row">
          <span class="chart__label" :title="row.name">{{ row.name }}</span>
          <div class="chart__track">
            <div class="chart__fill" :style="{ width: issuePercent(row) + '%' }"></div>
          </div>
          <span class="chart__val">{{ row.issuedQuantity }} {{ row.unit }}</span>
        </div>
      </div>

      <table class="table" data-test="stats-issue-table">
        <thead>
          <tr>
            <th>品目编号</th>
            <th>名称</th>
            <th>规格</th>
            <th>单位</th>
            <th>实验室</th>
            <th>当前库存</th>
            <th>区间发放量</th>
            <th>明细条数</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.consumableId" :data-test="'stats-issue-row-' + row.consumableId">
            <td>{{ row.itemCode }}</td>
            <td data-test="stats-issue-name">{{ row.name }}</td>
            <td>{{ row.specification || '—' }}</td>
            <td data-test="stats-issue-unit">{{ row.unit }}</td>
            <td>{{ row.labNameSnapshot || '—' }}</td>
            <td data-test="stats-issue-stock">{{ row.currentStock }}</td>
            <td data-test="stats-issue-quantity">{{ row.issuedQuantity }}</td>
            <td data-test="stats-issue-detail-count">{{ row.detailRowCount }}</td>
            <td>
              <router-link
                class="link"
                :to="{ path: '/stock-issue-orders', query: { consumableId: row.consumableId } }"
                data-test="stats-issue-drill"
              >
                查看发放明细
              </router-link>
            </td>
          </tr>
          <tr v-if="errorText">
            <td colspan="9" class="empty" data-test="stats-issue-failed">查询失败，原因见上方提示；可调整范围后重试</td>
          </tr>
          <tr v-if="!rows.length && !errorText">
            <td colspan="9" class="empty" data-test="stats-issue-empty">
              这段时间没有实际发放；申请与审核不算领用
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getItemStats } from '../api/stats'

import { listConsumableCategoryOptions } from '../api/catalog'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'
import { toLocalInput } from '../utils/format'

const route = useRoute()
const rows = ref([])
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const rangeHint = ref('')
const labOptions = ref([])
const categoryOptions = ref([])


const filters = reactive({ labId: '', categoryId: '', q: '', startAt: '', endAt: '' })
const role = computed(() => (session.user && session.user.role) || '')
const scopeHint = computed(() => '资产管理员：全校领用统计')
const detailRowSum = computed(() => rows.value.reduce((sum, row) => sum + (row.detailRowCount || 0), 0))
function issuePercent(row) {
  const quantities = rows.value.slice(0, 8)
    .filter(item => item.unit === row.unit)
    .map(item => Number(item.issuedQuantity))
  return Math.round(100 * row.issuedQuantity / Math.max(1, ...quantities))
}
const rangeText = computed(() => {
  if (!filters.startAt || !filters.endAt) return '未指定区间'
  return `${toLocalText(filters.startAt)} 至 ${toLocalText(filters.endAt)}（左闭右开）`
})

onMounted(async () => {
  if (route.query.labId) filters.labId = String(route.query.labId)
  if (route.query.consumableId) filters.q = String(route.query.consumableId)
  await Promise.all([loadLabOptions(), loadCategoryOptions()])
  thisMonth()
})

async function loadLabOptions() {
  try {
    const { data } = await listLabOptions({ page: 1, size: 100 })
    labOptions.value = data.items
  } catch (error) {
    labOptions.value = []
  }
}

async function loadCategoryOptions() {
  try {
    const { data } = await listConsumableCategoryOptions({ page: 1, size: 100 })
    categoryOptions.value = data.items
  } catch (error) {
    categoryOptions.value = []
  }
}

function toLocalText(value) {
  return String(value).replace('T', ' ')
}

function thisMonth() {
  const now = new Date()
  const start = new Date(now.getFullYear(), now.getMonth(), 1, 0, 0, 0)
  filters.startAt = toLocalInput(start)
  filters.endAt = toLocalInput(new Date(now.getTime() + 60_000))
  reload(1)
}

function resetFilters() {
  filters.labId = ''
  filters.categoryId = ''
  filters.q = ''
  rangeHint.value = ''
  thisMonth()
}

let querySequence = 0
async function reload() {
  const current = ++querySequence
  errorText.value = ''
  rangeHint.value = ''
  if (!filters.startAt || !filters.endAt) {
    rows.value = []
    rangeHint.value = '请选择统计的开始时间和结束时间。'
    return
  }
  const start = new Date(filters.startAt)
  const end = new Date(filters.endAt)
  if (!(start < end)) {
    rows.value = []
    rangeHint.value = '开始时间必须早于结束时间'
    return
  }
  try {
    const { data } = await getItemStats({
      startAt: start.toISOString(),
      endAt: end.toISOString(),
      labId: filters.labId,
      categoryId: filters.categoryId,
      itemCode: filters.q,
    })
    if (current === querySequence) rows.value = data.rows || []
  } catch (error) {
    if (current !== querySequence) return
    rows.value = []
    const info = describeError(error)
    errorText.value = info.message
    errorCode.value = info.code
    requestId.value = info.requestId
  }
}
</script>

<style scoped>
.chart {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 14px 18px;
  margin-bottom: 14px;
  display: grid;
  gap: 8px;
}
.chart__row {
  display: grid;
  grid-template-columns: 140px 1fr 90px;
  align-items: center;
  gap: 12px;
  font-size: 13px;
}
.chart__label {
  color: var(--ink);
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.chart__track {
  height: 10px;
  background: var(--bg-subtle, #eef2f6);
  border-radius: 999px;
  overflow: hidden;
}
.chart__fill {
  height: 100%;
  background: #2563eb;
  border-radius: 999px;
  transition: width 0.25s ease;
}
.chart__val {
  text-align: right;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

/* ---- 质感优化：汇总条与横向条形图 ---- */
.summary {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 6px;
  padding: 14px 18px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  box-shadow: none;
  font-size: 13px;
  color: var(--ink-2);
}
.summary strong {
  margin: 0 2px;
  font-size: 22px;
  font-weight: 600;
  line-height: 1.1;
  color: var(--ink);
  letter-spacing: -0.01em;
  font-variant-numeric: tabular-nums;
}
.summary .muted {
  margin-left: 6px;
  font-size: 12px;
}
.chart {
  margin-bottom: 0;
  padding: 16px 20px;
  gap: 12px;
  box-shadow: none;
}
.chart__row {
  gap: 14px;
  min-height: 22px;
  font-size: 13px;
}
.chart__label {
  color: var(--ink-2);
  font-weight: 500;
  text-align: right;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.chart__track {
  height: 8px;
  background: #eef2f6;
  border-radius: 4px;
}
.chart__fill {
  min-width: 2px;
  border-radius: 4px;
}
.chart__val {
  color: var(--ink);
  font-weight: 500;
  font-size: 12.5px;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}.chart__row {
  grid-template-columns: 150px 1fr 96px;
}
.chart__fill {
  background: var(--accent);
}
</style>