<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">耗材库存统计（P27）</span>
        <span class="rolehint" data-test="stats-stock-role-hint">{{ scopeHint }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice">
        这一页只看<strong>当前</strong>：库存、预警阈值、是否低于阈值，<strong>没有起止日期</strong>。
        历史领用去 P28（按实际发放区间聚合）。库存单位各不相同，所以这里给的是<strong>条数与状态</strong>，
        不把「支」「盒」加成一个总数。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="stats-stock-filter-lab">
            <option value="">全部（按我的范围）</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          耗材类别
          <select v-model="filters.consumableCategoryId" data-test="stats-stock-filter-category">
            <option value="">全部</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
          </select>
        </label>
        <label class="filters__field">
          预警
          <select v-model="filters.warningState" data-test="stats-stock-filter-warning">
            <option value="">全部</option>
            <option value="LOW">低于阈值</option>
            <option value="NORMAL">正常</option>
          </select>
        </label>
        <label class="filters__field">
          品目编号（精确）
          <input v-model.trim="filters.q" data-test="stats-stock-filter-q" placeholder="如 HC-0001" />
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="stats-stock-submit">统计</button>
          <button class="secondary" type="button" data-test="stats-stock-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="stats-stock-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>

      <div class="summary" data-test="stats-stock-summary">
        本页 <strong data-test="stats-stock-total">{{ total }}</strong> 个品目
        · 本页低于阈值 <strong data-test="stats-stock-low">{{ lowOnPage }}</strong> 个
        <span class="muted">· 口径：当前库存与阈值，不按日期切</span>
      </div>

      <table class="table" data-test="stats-stock-table">
        <thead>
          <tr>
            <th>编号</th>
            <th>名称</th>
            <th>类别</th>
            <th>规格</th>
            <th>单位</th>
            <th>实验室</th>
            <th>当前库存</th>
            <th>预警阈值</th>
            <th>预警</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id" :data-test="'stats-stock-row-' + row.code">
            <td>{{ row.code }}</td>
            <td data-test="stats-stock-name">{{ row.name }}</td>
            <td>{{ row.categoryName || '—' }}</td>
            <td>{{ row.specification || '—' }}</td>
            <td data-test="stats-stock-unit">{{ row.unit }}</td>
            <td>{{ row.labName || '—' }}</td>
            <td data-test="stats-stock-value">{{ row.stock }}</td>
            <td data-test="stats-stock-threshold">{{ row.warningThreshold }}</td>
            <td>
              <span :class="['tag', row.warningState === 'LOW' ? 'tag--warn' : 'tag--ok']" data-test="stats-stock-warning">
                {{ row.warningState === 'LOW' ? '低于阈值' : '正常' }}
              </span>
            </td>
            <td>
              <router-link
                class="link"
                :to="{ path: '/consumables', query: { id: row.id } }"
                data-test="stats-stock-drill"
              >
                查看品目
              </router-link>
            </td>
          </tr>
          <tr v-if="errorText">
            <td colspan="10" class="empty" data-test="stats-stock-failed">查询失败，原因见上方提示</td>
          </tr>
          <tr v-if="!rows.length && !errorText">
            <td colspan="10" class="empty" data-test="stats-stock-empty">没有符合条件的品目</td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <button class="secondary" :disabled="page <= 1" data-test="stats-stock-prev" @click="reload(page - 1)">上一页</button>
        <span data-test="stats-stock-pageinfo">第 {{ page }} / {{ totalPages || 1 }} 页 · 共 {{ total }} 条</span>
        <button class="secondary" :disabled="page >= totalPages" data-test="stats-stock-next" @click="reload(page + 1)">
          下一页
        </button>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { listConsumables } from '../api/consumables'
import { listConsumableCategoryOptions } from '../api/catalog'
import { listLabOptions } from '../api/labs'
import { describeError } from '../api/errors'
import { session } from '../stores/session'

const route = useRoute()
const rows = ref([])
const total = ref(0)
const totalPages = ref(0)
const page = ref(1)
const size = 20
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const labOptions = ref([])
const categoryOptions = ref([])

const filters = reactive({ labId: '', consumableCategoryId: '', warningState: '', q: '' })
const role = computed(() => (session.user && session.user.role) || '')
const scopeHint = computed(() => (role.value === 'ASSET_ADMIN' ? '本实验室' : '全量只读'))
const lowOnPage = computed(() => rows.value.filter((row) => row.warningState === 'LOW').length)

onMounted(async () => {
  if (route.query.labId) filters.labId = String(route.query.labId)
  if (route.query.warningState) filters.warningState = String(route.query.warningState)
  if (route.query.q) filters.q = String(route.query.q)
  await Promise.all([loadLabOptions(), loadCategoryOptions()])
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

async function loadCategoryOptions() {
  try {
    const { data } = await listConsumableCategoryOptions({ page: 1, size: 100 })
    categoryOptions.value = data.items
  } catch (error) {
    categoryOptions.value = []
  }
}

function resetFilters() {
  filters.labId = ''
  filters.consumableCategoryId = ''
  filters.warningState = ''
  filters.q = ''
  reload(1)
}

async function reload(target) {
  errorText.value = ''
  try {
    const { data } = await listConsumables({
      page: Math.max(1, target),
      size,
      q: filters.q,
      labId: filters.labId,
      consumableCategoryId: filters.consumableCategoryId,
      warningState: filters.warningState,
    })
    rows.value = data.items || []
    total.value = data.total
    totalPages.value = data.totalPages
    page.value = data.page
  } catch (error) {
    rows.value = []
    total.value = 0
    totalPages.value = 0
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
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 16px;
  align-items: flex-end;
  background: #fff;
  border: 1px solid var(--line);
  padding: 14px;
  border-radius: var(--radius);
  margin-bottom: 14px;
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
.tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 12px;
}
.tag--warn {
  background: #fff1f0;
  color: #c0392b;
}
.tag--ok {
  background: #f2f7f2;
  color: #2f6b3a;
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
.pager {
  display: flex;
  align-items: center;
  gap: 12px;
  justify-content: flex-end;
  padding: 12px 0;
  font-size: 13px;
  color: var(--muted);
}
</style>