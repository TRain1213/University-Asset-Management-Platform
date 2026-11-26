<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">设备借用记录（P14）</span>
      </div>
      <div class="topbar__right">
        <span class="rolehint" data-test="borrow-role-hint">{{ roleHint }}</span>
      </div>
    </header>

    <main class="content">
      <p class="notice">
        借用记录只在<strong>整单借出成功</strong>后才有；登记归还只是「待确认」，设备仍算占用，
        管理员确认后借用才结束。这里显示两类状态：这条借用自己的状态（在用 / 待确认 / 已归还），
        以及这台设备<strong>此刻</strong>的状态投影（可能已经又被别人借走）。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          <span>申请号 / 资产编号</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="DA-YYYYMMDD-NNNN 或 S28C-D1" />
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

      <div class="pager">
        <span data-test="borrow-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="borrow-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="borrow-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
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
          <span>归还说明（可空，最多 500 字）</span>
          <textarea v-model.trim="form.note" rows="3" data-test="return-note" placeholder="例如：外观完好"></textarea>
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
          <div><dt>借出时间</dt><dd class="mono">{{ pick.borrowedAt }}</dd></div>
          <div><dt>预计归还</dt><dd class="mono">{{ pick.expectedReturnAt || '—' }}</dd></div>
          <div><dt>确认归还时间</dt><dd class="mono">{{ pick.endedAt || '—' }}</dd></div>
          <div><dt>借用状态</dt><dd>{{ STATE_LABEL[pick.state] || pick.state }}</dd></div>
          <div><dt>设备当前状态</dt><dd>{{ pick.displayStatus }} / 可借 {{ pick.canBorrow ? '是' : '否' }}</dd></div>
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

const STATE_LABEL = { BORROWED: '在用', RETURN_PENDING: '待确认归还', RETURNED: '已归还' }
const route = useRoute()
const router = useRouter()

const items = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(20)
const totalPages = ref(0)
const loading = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const actionText = ref('')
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
  if (isAssetAdmin.value) return '本实验室全部借用；归还确认在 P15'
  return '全部实验室只读；不能登记或确认'
})

function shortTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return value
  const pad = (n) => String(n).padStart(2, '0')
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate()) +
    ' ' + pad(date.getHours()) + ':' + pad(date.getMinutes())
}

function stateClass(state) {
  if (state === 'BORROWED') return 'pill--warn'
  if (state === 'RETURN_PENDING') return 'pill--info'
  if (state === 'RETURNED') return 'pill--ok'
  return ''
}

function clearMessages() {
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
}

function fail(error) {
  const api = error instanceof ApiError ? error : null
  errorText.value = api ? api.message : String(error)
  errorCode.value = api ? api.code : ''
  requestId.value = api ? api.requestId : ''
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
    size: size.value,
    q: filters.q || undefined,
    state: filters.state || undefined,
    labId: isUser.value ? undefined : filters.labId || undefined,
  }
  try {
    const result = isUser.value ? await listMyBorrows(params) : await listBorrows(params)
    items.value = result.data.items || []
    total.value = result.data.total || 0
    totalPages.value = result.data.totalPages || 0
    page.value = result.data.page || target
    requestId.value = result.requestId
  } catch (error) {
    items.value = []
    total.value = 0
    totalPages.value = 0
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
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    const payload = { borrowId: pick.value.id, conditionNote: form.note || '外观完好' }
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
.filters__field input, .filters__field select { min-width: 180px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
.filters__actions { display: flex; gap: 8px; }
.primary { padding: 7px 14px; border: 1px solid var(--accent, #353841); background: var(--accent, #353841); color: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.secondary { padding: 7px 14px; border: 1px solid var(--line, #e8ebf0); background: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.banner { margin: 0; padding: 8px 12px; border-radius: var(--radius, 2px); font-size: 13px; }
.banner--error { background: #fdf2f2; color: #a12622; }
.banner--ok { background: #f1f8f2; color: #1f6b3a; }
.banner__rid { margin-left: 8px; color: var(--muted, #606978); }
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th, .table td { padding: 8px 10px; border-bottom: 1px solid var(--line, #e8ebf0); text-align: left; vertical-align: middle; }
.table th { background: var(--tint, #f0f0f2); font-weight: 600; font-size: 12px; color: var(--muted, #606978); }
.table__actions { white-space: nowrap; }
.table__empty { text-align: center; color: var(--muted, #606978); padding: 24px 0; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.ellipsis { max-width: 220px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.link { margin-right: 8px; padding: 0; border: 0; background: none; color: #2f5fd0; font-size: 13px; cursor: pointer; }
.pill { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 12px; background: var(--tint, #f0f0f2); }
.pill--warn { background: #fdf6ec; color: #8a5a00; }
.pill--info { background: #eef3fd; color: #2f5fd0; }
.pill--ok { background: #f1f8f2; color: #1f6b3a; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted, #606978); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 27, 0.32); display: flex; align-items: center; justify-content: center; padding: 24px; }
.dialog { width: 460px; max-height: 88vh; overflow: auto; background: #fff; border-radius: var(--radius, 2px); padding: 18px 20px; display: grid; gap: 12px; }
.dialog--wide { width: 640px; }
.dialog__title { margin: 0; font-size: 15px; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted, #606978); line-height: 1.6; }
.dialog__actions { display: flex; justify-content: flex-end; gap: 8px; }
.field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.field input, .field textarea { padding: 7px 9px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; }
.kv { margin: 0; display: flex; gap: 8px; font-size: 13px; }
.detail { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 8px 18px; font-size: 13px; }
.detail dt { color: var(--muted, #606978); font-size: 12px; }
.detail dd { margin: 2px 0 0; }
</style>
