<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">库存出入库流水</span>
        <span class="rolehint" data-test="records-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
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
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="耗材编号或名称" />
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
              该区间没有流水；入库或发放后才会出现记录
            </td>
          </tr>
        </tbody>
      </table>

      <AppPagination :page="page" :total="total" test-prefix="record" @change="reload" />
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
import { useListPage } from '../composables/useListPage'
import { formatDateTime as fmt, toLocalInput } from '../utils/format'

const route = useRoute()
const {
  items,
  total,
  page,
  size,
  totalPages,
  errorText,
  errorCode,
  requestId,
  clearMessages,
  fail,
  applyPage,
  clearRows,
} = useListPage(20)
const labOptions = ref([])
const filters = reactive({ startAt: '', endAt: '', direction: '', q: '', labId: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isSysAdmin = computed(() => false)
const roleHint = computed(() => '全部实验室流水；只读')

/** datetime-local 是本地钟面时间，查询要带时区，所以转成 ISO（UTC Z）。 */
function toIso(local) {
  if (!local) return ''
  const date = new Date(local)
  return Number.isNaN(date.getTime()) ? '' : date.toISOString()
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
  clearMessages()
  const target = nextPage || page.value
  try {
    const result = await listStockRecords({
      page: target,
      size,
      startAt: toIso(filters.startAt),
      endAt: toIso(filters.endAt),
      direction: filters.direction || undefined,
      q: filters.q || undefined,
      labId: isSysAdmin.value ? filters.labId || undefined : undefined,
    })
    applyPage(result.data, target)
    requestId.value = result.requestId
  } catch (error) {
    clearRows()
    fail(error)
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