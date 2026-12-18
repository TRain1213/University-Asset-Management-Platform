<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">设备归还记录</span>
      </div>
      <div class="topbar__right">
        <span class="rolehint" data-test="return-role-hint">{{ roleHint }}</span>
      </div>
    </header>

    <main class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          <span>资产编号 / 源申请号</span>
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="资产编号或源申请号" />
        </label>
        <label v-if="!isAssetAdmin" class="filters__field">
          <span>实验室</span>
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="lab.id">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          <span>状态</span>
          <select v-model="filters.status" data-test="filter-status">
            <option value="">全部</option>
            <option value="PENDING">待确认</option>
            <option value="CONFIRMED">已确认</option>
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

      <table class="table" data-test="return-table">
        <thead>
          <tr>
            <th>记录号</th>
            <th>源申请号</th>
            <th>资产编号</th>
            <th>设备</th>
            <th>登记人</th>
            <th>登记时间</th>
            <th>归还说明</th>
            <th>状态</th>
            <th>确认人</th>
            <th>确认时间</th>
            <th class="table__actions">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-if="loading">
            <td colspan="11" class="table__empty">加载中…</td>
          </tr>
          <tr v-else-if="!items.length">
            <td colspan="11" class="table__empty" data-test="return-empty">
              暂无归还记录；使用人员登记入口在「设备借用记录」
            </td>
          </tr>
          <tr v-for="row in items" :key="row.id" :data-test="'return-row-' + row.id">
            <td class="mono">{{ row.id }}</td>
            <td class="mono" data-test="return-applyno">{{ borrowOf(row) ? borrowOf(row).applyNo : '—' }}</td>
            <td class="mono" data-test="return-asset">{{ borrowOf(row) ? borrowOf(row).device.assetNo : '—' }}</td>
            <td class="ellipsis">{{ borrowOf(row) ? borrowOf(row).device.deviceName : '—' }}</td>
            <td>{{ row.registrant && row.registrant.name }}</td>
            <td class="mono">{{ shortTime(row.registeredAt) }}</td>
            <td class="ellipsis" :title="row.conditionNote">{{ row.conditionNote }}</td>
            <td>
              <span class="pill" :class="row.status === 'CONFIRMED' ? 'pill--ok' : 'pill--info'" data-test="return-status">
                {{ row.status === 'CONFIRMED' ? '已确认' : '待确认' }}
              </span>
            </td>
            <td>{{ row.confirmer ? row.confirmer.name : '—' }}</td>
            <td class="mono">{{ row.confirmedAt ? shortTime(row.confirmedAt) : '—' }}</td>
            <td class="table__actions">
              <button class="link" data-test="return-detail" @click="openDetail(row)">详情</button>
              <button
                v-if="isAssetAdmin && row.status === 'PENDING'"
                class="link"
                data-test="return-confirm-open"
                @click="openConfirm(row)"
              >确认归还</button>
              <button
                v-if="borrowOf(row)"
                class="link"
                data-test="return-go-borrow"
                @click="goBorrow(row)"
              >源借用</button>
            </td>
          </tr>
        </tbody>
      </table>

      <AppPagination :page="page" :total="total" test-prefix="return" @change="reload" />
    </main>

    <div v-if="dialog" class="mask" @click.self="dialog = null">
      <form v-if="dialog === 'confirm'" class="dialog" @submit.prevent="submitConfirm">
        <h2 class="dialog__title">确认归还</h2>
        <p class="dialog__hint">
          确认后关闭这一件的有效借用、设备回到可借；<strong>不解除维修限制</strong>。确认不可撤销。
        </p>
        <p class="kv"><span>资产编号</span><strong class="mono">{{ pick.assetNo || '—' }}</strong></p>
        <p class="kv"><span>源申请号</span><strong class="mono">{{ pick.applyNo || '—' }}</strong></p>
        <label class="field">
          <span>确认说明（可空，最多 500 字）</span>
          <textarea v-model.trim="form.remark" rows="3" data-test="confirm-remark" placeholder="例如：外观完好，配件齐全"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="confirm-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="confirm-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="confirm-submit">
            {{ submitting ? '提交中…' : '确认归还' }}
          </button>
        </div>
      </form>

      <div v-else-if="dialog === 'detail' && pick" class="dialog dialog--wide">
        <h2 class="dialog__title">归还详情</h2>
        <dl class="detail">
          <div><dt>记录号</dt><dd class="mono">{{ pick.id }}</dd></div>
          <div><dt>借用记录 ID</dt><dd class="mono">{{ pick.borrowId }}</dd></div>
          <div><dt>源申请号</dt><dd class="mono">{{ pick.applyNo || '—' }}</dd></div>
          <div><dt>资产编号</dt><dd class="mono">{{ pick.assetNo || '—' }}</dd></div>
          <div><dt>设备名称</dt><dd>{{ pick.deviceName || '—' }}</dd></div>
          <div><dt>实验室</dt><dd>{{ borrowOf(pick) ? borrowOf(pick).device.labName : '—' }}</dd></div>
          <div><dt>登记人</dt><dd>{{ pick.registrant && pick.registrant.name }}</dd></div>
          <div><dt>登记时间</dt><dd class="mono">{{ shortTime(pick.registeredAt) }}</dd></div>
          <div><dt>归还说明</dt><dd>{{ pick.conditionNote }}</dd></div>
          <div><dt>状态</dt><dd>{{ pick.status === 'CONFIRMED' ? '已确认' : '待确认（仍占用）' }}</dd></div>
          <div><dt>确认人</dt><dd>{{ pick.confirmer ? pick.confirmer.name : '—' }}</dd></div>
          <div><dt>确认时间</dt><dd class="mono">{{ shortTime(pick.confirmedAt) }}</dd></div>
          <div><dt>设备当前状态</dt><dd>{{ borrowOf(pick) ? displayStatusText(borrowOf(pick).displayStatus) : '—' }}</dd></div>
          <div><dt>维修限制</dt><dd>{{ borrowOf(pick) ? (borrowOf(pick).repairRestricted ? '受限（独立状态）' : '无') : '—' }}</dd></div>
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
import { getBorrow } from '../api/borrows'
import { confirmDeviceReturn, listDeviceReturns } from '../api/deviceReturns'
import { listLabOptions } from '../api/labs'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { displayStatusText, shortTimeDash as shortTime } from '../utils/format'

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
  fail,
  applyPage,
  clearRows,
} = useListPage(20)
const borrows = reactive({})
const labOptions = ref([])

const dialog = ref(null)
const pick = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({ remark: '' })
const filters = reactive({ q: '', status: '', labId: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const roleHint = computed(() => {
  if (isAssetAdmin.value) return '全校实验室归还确认；确认后关闭借用'
  if (false) return '全部实验室只读；不能确认'
  return '只显示本人归还登记；确认由资产管理员办理'
})

function borrowOf(row) {
  return row ? borrows[row.borrowId] : null
}

/** 归还记录本身不带资产号与申请号，按 borrowId 取一次借用详情补齐（同页缓存，最多 20 条）。 */
async function enrich(rows) {
  const missing = []
  rows.forEach((row) => {
    if (!row.borrowId) return
    if (!borrows[row.borrowId]) missing.push(row.borrowId)
  })
  await Promise.all(missing.map(async (borrowId) => {
    try {
      const result = await getBorrow(borrowId)
      borrows[borrowId] = result.data
    } catch (error) {
      borrows[borrowId] = null
    }
  }))
}

async function loadLabs() {
  if (isAssetAdmin.value) return
  try {
    const result = await listLabOptions()
    labOptions.value = result.data.items || []
  } catch (error) {
    labOptions.value = []
  }
}

async function reload(nextPage) {
  loading.value = true
  clearMessages(true)
  const target = nextPage || page.value
  const params = {
    page: target,
    size,
    q: filters.q || undefined,
    status: filters.status || undefined,
    labId: filters.labId || undefined,
  }
  try {
    const result = await listDeviceReturns(params)
    applyPage(result.data, target)
    requestId.value = result.requestId
    await enrich(items.value)
  } catch (error) {
    clearRows()
    fail(error)
  } finally {
    loading.value = false
  }
}

function resetFilters() {
  filters.q = ''
  filters.status = ''
  filters.labId = ''
  reload(1)
}

function openDetail(row) {
  pick.value = row
  dialog.value = 'detail'
}

function openConfirm(row) {
  pick.value = row
  form.remark = ''
  formError.value = ''
  dialog.value = 'confirm'
}

async function submitConfirm() {
  if (!pick.value) return
  submitting.value = true
  formError.value = ''
  errorText.value = ''
  errorCode.value = ''
  try {
    const payload = form.remark ? { remark: form.remark } : {}
    await confirmDeviceReturn(pick.value.id, payload, session.csrfToken)
    dialog.value = null
    await reload(page.value)
    actionText.value = '已确认归还，设备已释放；列表已刷新'
  } catch (error) {
    fail(error)
    formError.value = errorText.value
  } finally {
    submitting.value = false
  }
}

function goBorrow(row) {
  const info = borrowOf(row)
  const q = info ? info.applyNo : ''
  router.push({ path: '/device-borrows', query: q ? { q } : {} })
}

onMounted(async () => {
  if (route.query.q) filters.q = String(route.query.q)
  if (route.query.status) filters.status = String(route.query.status)
  await loadLabs()
  await reload(1)
})
</script>
