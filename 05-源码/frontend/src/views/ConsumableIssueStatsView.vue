<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">耗材实际领用统计（P28）</span>
        <span class="rolehint" data-test="stats-issue-role-hint">{{ scopeHint }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice">
        只算<strong>实际发放</strong>：区间内发放单上的数量之和，<strong>已申请未通过、已通过未发放都不计</strong>。
        区间必填成对、左闭右开 <code>[开始, 结束)</code>；「发放量」是数量之和，「明细条数」是发放明细的行数——
        两个数不一样，别拿条数当数量。单位不同不跨单位加总。
      </p>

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
        · 本页明细 <strong data-test="stats-issue-detail-rows">{{ detailRowSum }}</strong> 条
        <span class="muted">· 口径：{{ rangeText }}</span>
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
            <td>{{ codeOf(row) }}</td>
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
import { listConsumables } from '../api/consumables'
import { listConsumableCategoryOptions } from '../api/catalog'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'

const route = useRoute()
const rows = ref([])
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const rangeHint = ref('')
const labOptions = ref([])
const categoryOptions = ref([])
const codeById = ref({})

const filters = reactive({ labId: '', categoryId: '', q: '', startAt: '', endAt: '' })
const role = computed(() => (session.user && session.user.role) || '')
const scopeHint = computed(() => (role.value === 'ASSET_ADMIN' ? '本实验室' : '全量只读'))
const detailRowSum = computed(() => rows.value.reduce((sum, row) => sum + (row.detailRowCount || 0), 0))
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

/** 品目编号不在统计投影里（契约只给 id 与名称），按 id 精确回查一次补上编号。 */
async function fillCodes(list) {
  const missing = list.filter((row) => !codeById.value[row.consumableId])
  await Promise.all(
    missing.map(async (row) => {
      try {
        const { data } = await listConsumables({ page: 1, size: 1, consumableId: row.consumableId })
        const hit = (data.items || [])[0]
        if (hit) codeById.value[row.consumableId] = hit.code
      } catch (error) {
        // 回查失败就不显示编号，不编一个出来
      }
    }),
  )
}

function codeOf(row) {
  return codeById.value[row.consumableId] || '—'
}

function pad(value) {
  return String(value).padStart(2, '0')
}

function toLocalInput(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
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

async function reload() {
  errorText.value = ''
  rangeHint.value = ''
  if (!filters.startAt || !filters.endAt) {
    rows.value = []
    rangeHint.value = '区间必填成对：起止都选上再统计（后端缺一个就是参数错误）'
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
      consumableId: filters.q,
    })
    rows.value = data.rows || []
    await fillCodes(rows.value)
  } catch (error) {
    rows.value = []
    const info = describeError(error)
    errorText.value = info.message
    errorCode.value = info.code
    requestId.value = info.requestId
  }
}
</script>

<style scoped>
.frame {
  min-height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--tint);
}
.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 22px;
  background: #fff;
  border-bottom: 1px solid var(--line);
}
.topbar__left {
  display: flex;
  align-items: center;
  gap: 14px;
}
.topbar__title {
  font-weight: 600;
}
.back {
  color: var(--muted);
  text-decoration: none;
}
.rolehint {
  color: var(--muted);
  font-size: 12px;
}
.content {
  flex: 1;
  margin: 0 auto;
  width: min(1180px, 100%);
  padding: 18px 22px 40px;
}
.notice {
  background: #fff;
  border: 1px solid var(--line);
  border-left: 3px solid var(--accent);
  padding: 12px 14px;
  margin: 0 0 14px;
  color: #3a4150;
  line-height: 1.7;
  border-radius: var(--radius);
}
.notice code {
  background: #f2f4f8;
  padding: 1px 5px;
  border-radius: 3px;
}
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 16px;
  align-items: flex-end;
  background: #fff;
  border: 1px solid var(--line);
  padding: 14px;
  border-radius: var(--radius);
  margin-bottom: 10px;
}
.filters__field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
  color: var(--muted);
}
.filters__field select,
.filters__field input {
  min-width: 150px;
  height: 32px;
  padding: 0 8px;
  border: 1px solid var(--line);
  border-radius: var(--radius);
  background: #fff;
  font-size: 13px;
  color: #2b303b;
}
.filters__actions {
  display: flex;
  gap: 8px;
}
.primary,
.secondary {
  height: 32px;
  padding: 0 14px;
  border-radius: var(--radius);
  border: 1px solid var(--line);
  cursor: pointer;
  font-size: 13px;
}
.primary {
  background: var(--accent);
  color: #fff;
  border-color: var(--accent);
}
.secondary {
  background: #fff;
  color: #2b303b;
}
.hint {
  margin: 0 0 10px;
  color: #a83226;
  font-size: 13px;
}
.summary {
  background: #fff;
  border: 1px solid var(--line);
  padding: 10px 14px;
  border-radius: var(--radius);
  margin-bottom: 12px;
  font-size: 13px;
}
.muted {
  color: var(--muted);
}
.table {
  width: 100%;
  border-collapse: collapse;
  background: #fff;
  border: 1px solid var(--line);
  font-size: 13px;
}
.table th,
.table td {
  border-bottom: 1px solid var(--line);
  padding: 9px 10px;
  text-align: left;
  vertical-align: top;
}
.table th {
  background: #fafbfd;
  color: var(--muted);
  font-weight: 500;
  white-space: nowrap;
}
.empty {
  text-align: center;
  color: var(--muted);
  padding: 22px;
}
.link {
  color: var(--accent);
  text-decoration: none;
}
.banner {
  padding: 10px 14px;
  border-radius: var(--radius);
  margin: 0 0 12px;
  font-size: 13px;
}
.banner--error {
  background: #fff1f0;
  border: 1px solid #f3c0bb;
  color: #a83226;
}
.banner__rid {
  margin-left: 12px;
  color: #a83226;
  opacity: 0.8;
}
</style>