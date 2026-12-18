<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">设备状态分布</span>
        <span class="rolehint" data-test="stats-device-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <form class="filters" @submit.prevent="reload">
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部（按我的范围）</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          设备类别
          <select v-model="filters.deviceCategoryId" data-test="filter-category">
            <option value="">全部</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">统计</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>

      <div class="summary" data-test="stats-total">
        当前共 <strong data-test="stats-total-value">{{ stats.total }}</strong> 台设备
        <span v-if="stats.asOf" class="muted">· 统计时刻 {{ timeText(stats.asOf) }}</span>
        <span class="muted">· 六桶合计 {{ bucketSum }} 台</span>
      </div>

      <div v-if="stats.buckets.length" class="chart" data-test="stats-device-chart">
        <div v-for="bucket in stats.buckets" :key="'bar-' + bucket.displayStatus" class="chart__row">
          <span class="chart__label">{{ label(bucket.displayStatus) }}</span>
          <div class="chart__track">
            <div class="chart__fill" :style="{ width: barPercent(bucket.count) + '%' }"></div>
          </div>
          <span class="chart__val">{{ bucket.count }} ({{ barPercent(bucket.count) }}%)</span>
        </div>
      </div>

      <div class="cards">
        <div
          v-for="bucket in stats.buckets"
          :key="bucket.displayStatus"
          class="card"
          :data-test="'stats-bucket-' + bucket.displayStatus"
        >
          <div class="card__head">
            <span class="card__name">{{ label(bucket.displayStatus) }}</span>
            <span class="card__count" :data-test="'stats-count-' + bucket.displayStatus">{{ bucket.count }}</span>
          </div>
          <p class="card__hint">{{ hint(bucket.displayStatus) }}</p>
          <a
            class="card__link"
            :href="drillHref(bucket)"
            :data-test="'stats-drill-' + bucket.displayStatus"
            @click.prevent="drill(bucket)"
          >
            查看这些设备
          </a>
        </div>
      </div>

      <p v-if="!stats.buckets.length" class="empty" data-test="stats-empty">
        还没有统计结果：先点「统计」，或换一个共享范围内的实验室
      </p>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getDeviceStats } from '../api/stats'
import { listLabOptions } from '../api/labs'
import { listDeviceCategoryOptions } from '../api/catalog'
import { session } from '../stores/session'
import { formatDateTime as timeText } from '../utils/format'

const router = useRouter()
const stats = reactive({ asOf: '', total: 0, buckets: [] })
const filters = reactive({ labId: '', deviceCategoryId: '' })
const labOptions = ref([])
const categoryOptions = ref([])
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')

const roleHint = computed(() => '资产管理员：全校设备分布')
const bucketSum = computed(() => stats.buckets.reduce((sum, bucket) => sum + Number(bucket.count || 0), 0))
function barPercent(count) {
  const total = Number(stats.total || 0)
  if (total <= 0) return 0
  return Math.round((Number(count || 0) / total) * 100)
}

// 展示态到「怎么读」的对照，跟设备列表同一套六桶，不新造第七个
const LABELS = {
  AVAILABLE: '可借（空闲）',
  REPAIRING: '维修中 / 受限',
  BORROWED: '借用中',
  BORROWED_REPAIRING: '借用中且维修受限',
  RETURN_PENDING: '待确认归还',
  RETURN_PENDING_REPAIRING: '待确认归还且维修受限',
}

const HINTS = {
  AVAILABLE: '无有效借用、无未闭合报修，且实验室/型号/类别都启用',
  REPAIRING: '有未闭合报修或维修限制标记，不能借出',
  BORROWED: '存在未结束的借用；在借期间不占其他申请',
  BORROWED_REPAIRING: '借用没结束，同时被报修限制——归还确认后才可能恢复可借',
  RETURN_PENDING: '已登记归还但管理员未确认，设备仍算占用',
  RETURN_PENDING_REPAIRING: '待确认归还 + 维修限制，两个条件都得处理完',
}

function label(status) {
  return LABELS[status] || status
}

function hint(status) {
  return HINTS[status] || ''
}

function drillParams(bucket) {
  const params = new URLSearchParams()
  params.set('displayStatus', bucket.displayStatus)
  if (bucket.drilldownLabId) params.set('labId', String(bucket.drilldownLabId))
  if (bucket.drilldownCategoryId) params.set('deviceCategoryId', String(bucket.drilldownCategoryId))
  return params.toString()
}

function drillHref(bucket) {
  // 契约给的 drilldownPath 是接口路径；页面侧对应设备列表路由
  return '/devices?' + drillParams(bucket)
}

function drill(bucket) {
  router.push(drillHref(bucket))
}

async function reload() {
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  try {
    const { data } = await getDeviceStats({ labId: filters.labId, deviceCategoryId: filters.deviceCategoryId })
    stats.asOf = data.asOf
    stats.total = data.total
    stats.buckets = data.buckets
  } catch (error) {
    errorText.value = error.message
    errorCode.value = error.code
    requestId.value = error.requestId
  }
}

function resetFilters() {
  filters.labId = ''
  filters.deviceCategoryId = ''
  reload()
}

onMounted(async () => {
  try {
    const [labs, categories] = await Promise.all([listLabOptions(), listDeviceCategoryOptions()])
    labOptions.value = labs.data.items || []
    categoryOptions.value = categories.data.items || []
  } catch {
    // 下拉失败不影响统计本身
  }
  await reload()
})
</script>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(250px, 1fr));
  gap: 14px;
}
.card {
  background: var(--surface);
  border: 1px solid var(--line);
  border-top: 3px solid var(--accent);
  border-radius: var(--radius);
  box-shadow: var(--shadow-xs);
  padding: 16px 18px;
  display: grid;
  gap: 8px;
}
.card__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}
.card__name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--ink);
}
.card__count {
  font-size: 26px;
  font-weight: 700;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
}
.card__hint {
  margin: 0;
  font-size: 12px;
  color: var(--muted);
  line-height: 1.55;
}
.card__link {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--accent);
  text-decoration: none;
  cursor: pointer;
}
.card__link:hover {
  text-decoration: underline;
}
.chart {
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 14px 18px;
  margin-bottom: 14px;
  display: grid;
  gap: 10px;
}
.chart__row {
  display: grid;
  grid-template-columns: 110px 1fr 84px;
  align-items: center;
  gap: 12px;
  font-size: 13px;
}
.chart__label {
  color: var(--ink);
  font-weight: 500;
}
.chart__track {
  height: 10px;
  background: var(--bg-subtle, #eef2f6);
  border-radius: 999px;
  overflow: hidden;
}
.chart__fill {
  height: 100%;
  background: var(--accent, #0f766e);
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
  grid-template-columns: 96px 1fr 96px;
}
.cards {
  gap: 16px;
}
.card {
  position: relative;
  border-top: 1px solid var(--line);
  box-shadow: none;
  padding: 18px 20px 16px;
  gap: 6px;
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
.card:hover {
  border-color: var(--line-strong);
}
.card__name {
  font-size: 12.5px;
  font-weight: 500;
  color: var(--muted);
}
.card__count {
  font-size: 30px;
  font-weight: 600;
  line-height: 1.15;
  letter-spacing: -0.02em;
}
.card__hint {
  color: var(--muted);
  line-height: 1.6;
}
.card__link {
  justify-self: start;
  margin-top: 2px;
  padding-top: 10px;
  width: 100%;
  border-top: 1px solid #edf1f5;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--accent);
  text-decoration: none;
}
.card__link:hover {
  color: var(--accent-active);
}</style>