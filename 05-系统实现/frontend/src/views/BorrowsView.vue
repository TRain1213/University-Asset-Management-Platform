<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">设备借用记录</span>
      </div>
      <div class="topbar__right">
        <span class="rolehint" data-test="borrow-role-hint">{{ roleHint }}</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          <span>申请号 / 资产编号</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="申请号或资产编号" />
        </label>
        <label v-if="!isUser" class="filters__field">
          <span>实验室</span>
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>归还状态</span>
          <select v-model="filters.state" data-test="filter-state">
            <option value="">全部</option>
            <option value="BORROWED">在用</option>
            <option value="RETURN_PENDING">待确认归还</option>
            <option value="RETURNED">已归还</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span class="banner__rid">请求号 {{ requestId || '无服务端请求号' }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="borrow-table">
        <thead>
          <tr>
            <th>申请号</th>
            <th>资产编号</th>
            <th>设备</th>
            <th>借用人</th>
            <th>实验室</th>
            <th>借出办理人</th>
            <th>借出时间</th>
            <th>预计归还</th>
            <th>确认归还</th>
            <th>状态</th>
            <th>维修限制</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="12" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td colspan="12" class="table__empty" data-test="borrow-empty">
              暂无实际借用；待审核、已驳回、尚未借出的申请不会出现在这里
            </td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'borrow-row-' + row.device.assetNo">
            <td class="mono">{{ row.applyNo }}</td>
            <td class="mono" data-test="borrow-asset">{{ row.device.assetNo }}</td>
            <td class="ellipsis" :title="row.device.deviceName">{{ row.device.deviceName }}</td>
            <td>{{ row.borrower && row.borrower.name }}</td>
            <td>{{ row.device.labName }}</td>
            <td>{{ row.lender && row.lender.name }}</td>
            <td class="mono">{{ shortTime(row.borrowedAt) }}</td>
            <td class="mono">{{ shortTime(row.expectedReturnAt) }}</td>
            <td class="mono">{{ row.endedAt ? shortTime(row.endedAt) : '—' }}</td>
            <td>
              <span class="pill" :class="stateClass(row.state)" data-test="borrow-state">{{ STATE_LABEL[row.state] || row.state }}</span>
            </td>
            <td>{{ row.repairRestricted ? '受限' : '无' }}</td>
            <td class="table__actions">
              <button class="link" data-test="borrow-detail" @click="openDetail(row)">详情</button>
              <button
                v-if="isUser && row.state === 'BORROWED'"
                class="link"
                data-test="borrow-register-open"
                @click="openRegister(row)"
              >登记归还</button>
              <button class="link" data-test="borrow-go-returns" @click="goReturns(row)">归还记录</button>
              <button class="link" data-test="borrow-go-apply" @click="goApply(row)">源申请</button>
            </td>
          </tr>
        </tbody>
      </table>

      <AppPagination :page="page" :total="total" test-prefix="borrow" @change="reload" />
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form v-if="dialog === 'register'" class="dialog" @submit.prevent="submitRegister">
        <h2 class="dialog__title">登记此件归还</h2>
        <p class="dialog__hint">
          登记后进入<strong>待管理员确认</strong>，未确认前设备仍算占用；数量固定为 1（按件登记）。
          设备有损坏请另外报案，损坏描述不会自动解除维修限制。
        </p>
        <p class="kv"><span>资产编号</span><strong class="mono">{{ pick && pick.device.assetNo }}</strong></p>
        <p class="kv"><span>源申请号</span><strong class="mono">{{ pick && pick.applyNo }}</strong></p>
        <label class="field">
          <span>归还数量</span>
          <input value="1" readonly data-test="return-quantity" />
        </label>
        <label class="field">
          <span>归还说明（必填，最多 500 字）</span>
          <textarea v-model.trim="form.note" rows="3" maxlength="500" required data-test="return-note" placeholder="例如：外观完好"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="return-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="return-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="return-submit">
            {{ submitting ? '提交中…' : '登记归还' }}
          </button>
        </div>
      </form>

      <div v-else-if="dialog === 'detail' && pick" class="dialog dialog--wide">
        <h2 class="dialog__title">按件借用详情</h2>
        <dl class="detail">
          <div><dt>申请号</dt><dd class="mono">{{ pick.applyNo }}</dd></div>
          <div><dt>资产编号</dt><dd class="mono">{{ pick.device.assetNo }}</dd></div>
          <div><dt>设备名称</dt><dd>{{ pick.device.deviceName }}</dd></div>
          <div><dt>类别 / 型号</dt><dd>{{ pick.device.categoryName }} / {{ pick.device.modelName }}</dd></div>
          <div><dt>规格</dt><dd>{{ pick.device.specification || '—' }}</dd></div>
          <div><dt>实验室</dt><dd>{{ pick.device.labName }}</dd></div>
          <div><dt>借用人</dt><dd>{{ pick.borrower && pick.borrower.name }}</dd></div>
          <div><dt>借出办理人</dt><dd>{{ pick.lender && pick.lender.name }}</dd></div>
          <div><dt>借出时间</dt><dd class="mono">{{ shortTime(pick.borrowedAt) }}</dd></div>
          <div><dt>预计归还</dt><dd class="mono">{{ shortTime(pick.expectedReturnAt) }}</dd></div>
          <div><dt>确认归还时间</dt><dd class="mono">{{ shortTime(pick.endedAt) }}</dd></div>
          <div><dt>借用状态</dt><dd>{{ STATE_LABEL[pick.state] || pick.state }}</dd></div>
          <div><dt>设备当前状态</dt><dd>{{ DISPLAY_STATUS_LABEL[pick.displayStatus] || pick.displayStatus }} / 可借：{{ pick.canBorrow ? '是' : '否' }}</dd></div>
          <div><dt>维修限制</dt><dd>{{ pick.repairRestricted ? '受限' : '无' }}</dd></div>
          <div><dt>归还记录</dt><dd class="mono">{{ pick.returnId || '尚无' }}</dd></div>
        </dl>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="detail-close" @click="dialog = null">关闭</button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ApiError } from '../api/http'
import { getBorrow, listBorrows, listMyBorrows } from '../api/borrows'
import { registerDeviceReturn } from '../api/deviceReturns'
import { listLabOptions } from '../api/labs'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { shortTimeDash as shortTime } from '../utils/format'

const STATE_LABEL = { BORROWED: '在用', RETURN_PENDING: '待确认归还', RETURNED: '已归还' }
const DISPLAY_STATUS_LABEL = {
  AVAILABLE: '可借',
  BORROWED: '已借出',
  RETURN_PENDING: '归还待确认',
  REPAIRING: '维修中',
  BORROWED_REPAIRING: '借出且维修中',
  RETURN_PENDING_REPAIRING: '归待确认且维修中',
  DISABLED: '已停用',
}
const route = useRoute()
const router = useRouter()

const {
  items,
  total,
  page,
  size,
  totalPages,
  loading,
  errorText,
  errorCode,
  requestId,
  actionText,
  clearMessages,
  fail: listFail,
  applyPage,
  clearRows,
} = useListPage(20)
const labOptions = ref([])

const dialog = ref(null)
const pick = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({ note: '' })

const filters = reactive({ q: '', state: '', labId: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isUser = computed(() => role.value === 'USER')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const roleHint = computed(() => {
  if (isUser.value) return '只显示本人借用；登记归还在本页'
  if (isAssetAdmin.value) return '查看全校借用记录，归还确认请前往「设备归还记录」'
  return '全部实验室只读；不能登记或确认'
})

function stateClass(state) {
  if (state === 'BORROWED') return 'pill--warn'
  if (state === 'RETURN_PENDING') return 'pill--info'
  if (state === 'RETURNED') return 'pill--ok'
  return ''
}

function fail(error) {
  const api = error instanceof ApiError ? error : null
  listFail(error)
  if (api && api.fields && api.fields.length) {
    formError.value = api.fields.map((f) => f.field + '：' + f.code).join('；')
  }
}

async function loadLabs() {
  if (isUser.value) return
  try {
    const result = await listLabOptions()
    labOptions.value = result.data.items || []
  } catch (error) {
    labOptions.value = []
  }
}

async function reload(nextPage) {
  loading.value = true
  clearMessages()
  actionText.value = ''
  const target = nextPage || page.value
  const params = {
    page: target,
    size,
    q: filters.q || undefined,
    state: filters.state || undefined,
    labId: isUser.value ? undefined : filters.labId || undefined,
  }
  try {
    const result = isUser.value ? await listMyBorrows(params) : await listBorrows(params)
    applyPage(result.data, target)
    requestId.value = result.requestId
  } catch (error) {
    clearRows()
    fail(error)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.q = ''
  filters.state = ''
  filters.labId = ''
  reload(1)
}

function openDetail(row) {
  pick.value = row
  dialog.value = 'detail'
}

function openRegister(row) {
  pick.value = row
  form.note = ''
  formError.value = ''
  dialog.value = 'register'
}

async function submitRegister() {
  if (!pick.value) return
  if (!form.note) {
    formError.value = '请填写归还说明（例如：外观完好或具体损坏情况）'
    return
  }
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    const payload = { borrowId: pick.value.id, conditionNote: form.note }
    await registerDeviceReturn(payload, session.csrfToken)
    dialog.value = null
    await reload(page.value)
    actionText.value = '已登记归还，等待管理员确认（未确认前设备仍占用）'
  } catch (error) {
    fail(error)
    formError.value = errorText.value
  } finally {
    submitting.value = false
  }
}

function goReturns(row) {
  router.push({ path: '/device-returns', query: { q: row.applyNo } })
}

function goApply(row) {
  router.push({ path: '/device-applications', query: { q: row.applyNo } })
}

onMounted(async () => {
  // 只认 q / state；首页曾经的 active=1 没有对应的筛选维度，已从 HomeView 去掉，
  // 万一旧链接还带着这个参数，这里直接忽略（页面显示「归还状态：全部」）。
  if (route.query.q) {
    filters.q = String(route.query.q)
  }
  if (route.query.state) {
    filters.state = String(route.query.state)
  }
  await loadLabs()
  await reload(1)
})
</script>
