<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">耗材库存统计</span>
        <span class="rolehint" data-test="stats-stock-role-hint">{{ scopeHint }}</span>
      </div>
    </div>

    <div class="content">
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
const scopeHint = computed(() => '管理员全量')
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