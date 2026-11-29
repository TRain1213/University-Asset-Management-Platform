<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">耗材发放单</span>
      </div>
      <div class="topbar__right">
        <span class="rolehint" data-test="issue-scope">{{ scopeHint }}</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          <span>发放单号 / 申请号</span>
          <input v-model.trim="filters.q" data-test="issue-filter-q" placeholder="SI-YYYYMMDD-NNNN 或 CA-…" />
        </label>
        <label v-if="!isAssetAdmin" class="filters__field">
          <span>实验室</span>
          <select v-model="filters.labId" data-test="issue-filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="issue-filter-submit">查询</button>
          <button class="secondary" type="button" data-test="issue-filter-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="issue-page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>

      <table class="table" data-test="issue-table">
        <thead>
          <tr>
            <th>发放单号</th>
            <th>源申请号</th>
            <th>品目</th>
            <th>数量</th>
            <th v-if="showStock">变动前 / 后库存</th>
            <th>领用人</th>
            <th>实际发放人</th>
            <th>实验室</th>
            <th>实际发放时间</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id" :data-test="'issue-row-' + row.orderNo">
            <td>{{ row.orderNo }}</td>
            <td data-test="issue-apply-no">{{ row.applyNo || '—' }}</td>
            <td>
              {{ row.items[0].consumable.name }}
              <span class="muted">（{{ row.items[0].consumable.specification }} · {{ row.items[0].consumable.categoryName }}）</span>
            </td>
            <td data-test="issue-quantity">{{ row.items[0].quantity }} {{ row.items[0].consumable.unit }}</td>
            <td v-if="showStock" data-test="issue-stock-span">
              {{ row.beforeStock === null ? '—' : row.beforeStock }} → {{ row.afterStock === null ? '—' : row.afterStock }}
            </td>
            <td>{{ row.recipient.name }}</td>
            <td>{{ row.issuer.name }}</td>
            <td>{{ row.labNameSnapshot }}</td>
            <td>{{ shortTime(row.eventAt) }}</td>
            <td class="table__actions">
              <button class="link" data-test="issue-detail" @click="openDetail(row)">详情</button>
              <router-link
                class="link"
                :to="{ path: '/consumable-applications', query: { q: row.applyNo } }"
                data-test="issue-go-apply"
              >
                源申请
              </router-link>
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td :colspan="showStock ? 10 : 9" class="empty" data-test="issue-empty">
              暂无已发放单；待审核和待发放申请不进入本列表。
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <button class="secondary" :disabled="page <= 1" data-test="issue-prev" @click="reload(page - 1)">上一页</button>
        <span data-test="issue-pageinfo">第 {{ page }} / {{ totalPages || 1 }} 页 · 共 {{ total }} 条</span>
        <span v-if="quantityTotal !== null" class="muted" data-test="issue-total">
          当前筛选范围数量合计 {{ quantityTotal }}（同品目同单位，非本页行数）
        </span>
        <button class="secondary" :disabled="page >= totalPages" data-test="issue-next" @click="reload(page + 1)">下一页</button>
      </div>
    </main>

    <div v-if="detail" class="mask" @click.self="detail = null">
      <div class="dialog" data-test="issue-detail-dialog">
        <h3>{{ detail.orderNo }}</h3>
        <dl class="detail">
          <dt>状态</dt>
          <dd>POSTED（事实单据；无草稿态，无二次发放）</dd>
          <dt>源申请号</dt>
          <dd>{{ detail.applyNo || detail.applyId }}</dd>
          <dt>品目 / 数量</dt>
          <dd>
            {{ detail.items[0].consumable.name }}（{{ detail.items[0].consumable.specification }}）×
            {{ detail.items[0].quantity }} {{ detail.items[0].consumable.unit }}
          </dd>
          <dt>类别快照</dt>
          <dd>{{ detail.items[0].consumable.categoryName }}</dd>
          <dt>领用人</dt>
          <dd>{{ detail.recipient.name }}</dd>
          <dt>实际发放人 / 时间</dt>
          <dd>{{ detail.issuer.name }} · {{ shortTime(detail.eventAt) }}</dd>
          <dt>实验室快照</dt>
          <dd>{{ detail.labNameSnapshot }}</dd>
          <dt>用途快照</dt>
          <dd>{{ detail.purpose || '—' }}</dd>
          <dt>库存变动</dt>
          <dd>{{ detail.beforeStock === null ? '—' : detail.beforeStock }} → {{ detail.afterStock === null ? '—' : detail.afterStock }}</dd>
          <dt>备注</dt>
          <dd>{{ detail.remark || '—' }}</dd>
        </dl>
        <div class="dialog__actions">
          <button class="secondary" data-test="issue-close" @click="detail = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getIssueOrder, listIssueOrders } from '../api/issueOrders'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { shortTime } from '../utils/format'

const route = useRoute()
const {
  items: rows,
  total,
  totalPages,
  page,
  size,
  errorText,
  errorCode,
  requestId,
  fail,
  applyPage,
  clearRows,
} = useListPage(20)
const quantityTotal = ref(null)
const labOptions = ref([])
const detail = ref(null)

const filters = reactive({ q: '', labId: '', consumableId: '' })
const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN' || role.value === 'SYSTEM_ADMIN')
// 页面清单：USER 不看管理余额历史。
const showStock = computed(() => role.value === 'ASSET_ADMIN' || role.value === 'SYSTEM_ADMIN')
const scopeHint = computed(() => {
  if (role.value === 'USER') return '只看本人领用的发放单'
  if (isAssetAdmin.value) return '本实验室发放单'
  return '全量只读'
})

onMounted(async () => {
  if (route.query.q) filters.q = String(route.query.q)
  if (route.query.consumableId) filters.consumableId = String(route.query.consumableId)
  await loadLabOptions()
  await reload(1)
})

async function loadLabOptions() {
  try {
    const { data } = await listLabOptions({ page: 1, size: 100 })
    labOptions.value = data.items
  } catch (error) {
    labOptions.value = []
  }
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.consumableId = ''
  reload(1)
}

async function reload(target) {
  errorText.value = ''
  try {
    const { data } = await listIssueOrders({
      page: Math.max(1, target),
      size,
      q: filters.q,
      labId: filters.labId,
      consumableId: filters.consumableId,
    })
    applyPage(data, target)
    quantityTotal.value = data.quantityTotal === undefined ? null : data.quantityTotal
  } catch (error) {
    clearRows()
    quantityTotal.value = null
    fail(error)
  }
}

async function openDetail(row) {
  detail.value = row
  try {
    const { data } = await getIssueOrder(row.id)
    detail.value = data
  } catch (error) {
    const info = describeError(error)
    errorText.value = info.message
    errorCode.value = info.code
    requestId.value = info.requestId
  }
}
</script>