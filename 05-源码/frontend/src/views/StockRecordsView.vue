<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">库存出入库流水（P22）</span>
        <span class="rolehint" data-test="records-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice">
        流水是只读的：每条都由一次入库或发放连带产生，入库为正、发放为负，恒有
        <strong>变动后 = 变动前 + 变动量</strong>。这里只展示流水，不提供任何写入；
        当前库存请以耗材目录页的余额为准。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          开始时间
          <input v-model="filters.startAt" type="datetime-local" data-test="filter-start" />
        </label>
        <label class="filters__field">
          结束时间
          <input v-model="filters.endAt" type="datetime-local" data-test="filter-end" />
        </label>
        <label class="filters__field">
          方向
          <select v-model="filters.direction" data-test="filter-direction">
            <option value="">全部</option>
            <option value="IN">入库</option>
            <option value="OUT">发放</option>
          </select>
        </label>
        <label class="filters__field">
          物料编号 / 名称
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="S33C-S1" />
        </label>
        <label class="filters__field" v-if="isSysAdmin">
          实验室
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">最近 30 天</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>

      <table class="table" data-test="record-table">
        <thead>
          <tr>
            <th>时间</th>
            <th>方向</th>
            <th>物料</th>
            <th>变动量</th>
            <th>变动前</th>
            <th>变动后</th>
            <th>实验室</th>
            <th>操作人</th>
            <th>来源明细</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id" :data-test="'record-row-' + row.consumable.code">
            <td class="mono">{{ fmt(row.eventAt) }}</td>
            <td>
              <span class="pill" :class="row.direction === 'IN' ? 'pill--in' : 'pill--out'" data-test="record-direction">
                {{ row.direction === 'IN' ? '入库' : '发放' }}
              </span>
            </td>
            <td>{{ row.consumable.code }} · {{ row.consumable.name }}<span class="muted"> · {{ row.consumable.unit }}</span></td>
            <td class="mono" data-test="record-delta">{{ row.quantityDelta > 0 ? '+' + row.quantityDelta : row.quantityDelta }}</td>
            <td class="mono" data-test="record-before">{{ row.stockBefore }}</td>
            <td class="mono" data-test="record-after">{{ row.stockAfter }}</td>
            <td>{{ row.consumable.labName }}</td>
            <td>{{ row.operator.name }}</td>
            <td class="mono muted">{{ row.inboundItemId ? '入库明细 ' + row.inboundItemId : '发放明细 ' + row.issueItemId }}</td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="9" class="table__empty" data-test="record-empty">
              该区间没有流水；入库后才会出现记录（发放流水在 S35 之后）
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="record-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="record-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="record-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ApiError } from '../api/http'
import { listLabOptions } from '../api/labs'
import { listStockRecords } from '../api/stockRecords'
import { session } from '../stores/session'

const route = useRoute()
const items = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const totalPages = ref(0)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const labOptions = ref([])
const filters = reactive({ startAt: '', endAt: '', direction: '', q: '', labId: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isSysAdmin = computed(() => role.value === 'SYSTEM_ADMIN')
const roleHint = computed(() => (role.value === 'ASSET_ADMIN' ? '本实验室流水；只读' : '全部实验室流水；只读'))

function toLocalInput(date) {
  const pad = (n) => String(n).padStart(2, '0')
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate())
    + 'T' + pad(date.getHours()) + ':' + pad(date.getMinutes())
}

/** datetime-local 是本地钟面时间，查询要带时区，所以转成 ISO（UTC Z）。 */
function toIso(local) {
  if (!local) return ''
  const date = new Date(local)
  return Number.isNaN(date.getTime()) ? '' : date.toISOString()
}

function fmt(iso) {
  if (!iso) return '—'
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? iso : date.toLocaleString('zh-CN', { hour12: false })
}

function defaultRange() {
  // datetime-local 只到分钟，若直接取 now，区间尾会落在「当前这一分钟的开头」，
  // 刚提交的流水（本分钟 30 秒那一刻）就会被切掉。往后取整一分钟，保证「刚才」一定包含在内。
  const end = new Date(Math.ceil(Date.now() / 60000) * 60000)
  const start = new Date(end.getTime() - 30 * 24 * 3600 * 1000)
  filters.startAt = toLocalInput(start)
  filters.endAt = toLocalInput(end)
}

async function reload(nextPage) {
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  const target = nextPage || page.value
  try {
    const result = await listStockRecords({
      page: target,
      size: size.value,
      startAt: toIso(filters.startAt),
      endAt: toIso(filters.endAt),
      direction: filters.direction || undefined,
      q: filters.q || undefined,
      labId: isSysAdmin.value ? filters.labId || undefined : undefined,
    })
    items.value = result.data.items || []
    total.value = result.data.total || 0
    totalPages.value = result.data.totalPages || 0
    page.value = result.data.page || target
    requestId.value = result.requestId
  } catch (error) {
    const api = error instanceof ApiError ? error : null
    items.value = []
    total.value = 0
    totalPages.value = 0
    errorText.value = api ? api.message : String(error)
    errorCode.value = api ? api.code : ''
    requestId.value = api ? api.requestId : ''
  }
}

function resetFilters() {
  filters.direction = ''
  filters.q = ''
  filters.labId = ''
  defaultRange()
  reload(1)
}

onMounted(async () => {
  if (route.query.q) filters.q = String(route.query.q)
  defaultRange()
  if (isSysAdmin.value) {
    try {
      const labs = await listLabOptions()
      labOptions.value = labs.data.items || []
    } catch (error) {
      labOptions.value = []
    }
  }
  await reload(1)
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
.filters__field input, .filters__field select { min-width: 170px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
.filters__actions { display: flex; gap: 8px; }
.primary { padding: 7px 14px; border: 1px solid var(--accent, #353841); background: var(--accent, #353841); color: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.secondary { padding: 7px 14px; border: 1px solid var(--line, #e8ebf0); background: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.banner { margin: 0; padding: 8px 12px; border-radius: var(--radius, 2px); font-size: 13px; }
.banner--error { background: #fdf2f2; color: #a12622; }
.banner__rid { margin-left: 8px; color: var(--muted, #606978); }
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th, .table td { padding: 8px 10px; border-bottom: 1px solid var(--line, #e8ebf0); text-align: left; vertical-align: middle; }
.table th { background: var(--tint, #f0f0f2); font-weight: 600; font-size: 12px; color: var(--muted, #606978); }
.table__empty { text-align: center; color: var(--muted, #606978); padding: 24px 0; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.muted { color: var(--muted, #606978); }
.pill { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 12px; }
.pill--in { background: #f1f8f2; color: #1f6b3a; }
.pill--out { background: #fdf6ec; color: #8a5a00; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted, #606978); }
.pager__buttons { display: flex; gap: 8px; }
</style>