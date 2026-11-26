<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">设备状态分布（P26）</span>
        <span class="rolehint" data-test="stats-device-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice">
        六桶<strong>互斥</strong>：一台设备只进一个桶，所以六个数加起来等于设备总数。
        状态是<strong>此刻</strong>的——由「有效借用」与「未闭合报修」两个事实推导，没有历史区间可查；
        每张卡片的下钻直接复用设备列表的筛选，条数与卡片上的数字必须一致。
      </p>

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

const router = useRouter()
const stats = reactive({ asOf: '', total: 0, buckets: [] })
const filters = reactive({ labId: '', deviceCategoryId: '' })
const labOptions = ref([])
const categoryOptions = ref([])
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')

const isSystemAdmin = computed(() => session.user && session.user.role === 'SYSTEM_ADMIN')
const roleHint = computed(() =>
  isSystemAdmin.value ? '系统管理员：全量分布' : '资产管理员：仅本实验室',
)
const bucketSum = computed(() => stats.buckets.reduce((sum, bucket) => sum + Number(bucket.count || 0), 0))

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

function timeText(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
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
.frame { min-height: 100vh; background: #fff; color: #23262d; }
.topbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; padding: 14px 28px; border-bottom: 1px solid var(--line, #e8ebf0); }
.topbar__left { display: flex; align-items: center; gap: 14px; }
.topbar__title { font-size: 16px; font-weight: 600; }
.back { color: var(--muted, #606978); font-size: 13px; text-decoration: none; }
.rolehint { color: var(--muted, #606978); font-size: 12px; }
.content { padding: 20px 28px 40px; display: grid; gap: 14px; }
.notice { margin: 0; padding: 10px 12px; background: var(--tint, #f0f0f2); border-radius: var(--radius, 2px); font-size: 13px; line-height: 1.6; }
.filters { display: flex; flex-wrap: wrap; gap: 12px; align-items: flex-end; }
.filters__field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.filters__field select { min-width: 180px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
.filters__actions { display: flex; gap: 8px; }
.primary { padding: 7px 14px; border: 1px solid var(--accent, #353841); background: var(--accent, #353841); color: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.secondary { padding: 7px 14px; border: 1px solid var(--line, #e8ebf0); background: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.banner { margin: 0; padding: 8px 12px; border-radius: var(--radius, 2px); font-size: 13px; }
.banner--error { background: #fdf2f2; color: #a12622; }
.banner__rid { margin-left: 8px; color: var(--muted, #606978); }
.summary { font-size: 13px; }
.summary strong { font-size: 18px; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.muted { color: var(--muted, #606978); font-size: 12px; }
.cards { display: grid; grid-template-columns: repeat(auto-fill, minmax(240px, 1fr)); gap: 12px; }
.card { border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); padding: 12px 14px; display: grid; gap: 8px; background: #fff; }
.card__head { display: flex; align-items: baseline; justify-content: space-between; gap: 10px; }
.card__name { font-size: 13px; font-weight: 600; }
.card__count { font-size: 24px; font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.card__hint { margin: 0; font-size: 12px; color: var(--muted, #606978); line-height: 1.5; }
.card__link { font-size: 12px; color: #2f5fd0; text-decoration: none; cursor: pointer; }
.empty { margin: 0; color: var(--muted, #606978); font-size: 13px; }
</style>