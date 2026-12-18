<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">维修记录</span>
        <span class="rolehint" data-test="record-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          报修单号 / 资产编号
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="报修单号或资产编号" />
        </label>
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          结果
          <select v-model="filters.result" data-test="filter-result">
            <option value="">全部</option>
            <option value="REPAIRED">已修复</option>
            <option value="UNREPAIRED">未修复</option>
          </select>
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="record-table">
        <thead>
          <tr>
            <th>报修单号</th>
            <th>资产编号</th>
            <th>设备</th>
            <th>故障描述</th>
            <th>维修人</th>
            <th>结果</th>
            <th>费用</th>
            <th>完结时间</th>
            <th>记录人</th>
            <th>维修限制</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id" :data-test="'record-row-' + row.reportNo">
            <td class="mono">{{ row.reportNo }}</td>
            <td class="mono">{{ row.assetNo || '—' }}</td>
            <td>{{ row.deviceName }}</td>
            <td class="clamp">{{ row.faultDescription }}</td>
            <td>{{ row.repairerName }}</td>
            <td data-test="record-result">{{ RESULT_LABEL[row.result] || row.result }}</td>
            <td class="mono">{{ row.cost }}</td>
            <td>{{ shortTime(row.completedAt) }}</td>
            <td>{{ row.recorder ? row.recorder.name : '—' }}</td>
            <td data-test="record-restriction">{{ row.restrictionAfter === 'RELEASED' ? '已解除' : '仍受限' }}</td>
            <td class="table__actions">
              <button class="link" data-test="record-detail" @click="openDetail(row)">详情</button>
              <button class="link" data-test="record-go-report" @click="goReport(row)">源报修单</button>
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="11" class="table__empty" data-test="record-empty">
              暂无维修记录；没有记录不代表设备没报修——未完结的报修请查看「设备报修单」
            </td>
          </tr>
        </tbody>
      </table>

      <AppPagination :page="page" :total="total" test-prefix="record" @change="reload" />
    </div>

    <div v-if="dialog === 'form'" class="mask">
      <form class="dialog" @submit.prevent="submitForm">
        <h3 class="dialog__title">登记最终维修结果</h3>
        <p class="dialog__hint">源报修单必须处于「处理中」且尚无最终记录；一次登记即完结该报修单。</p>
        <p class="kv"><span>报修单</span><span class="mono" data-test="form-report-no">{{ form.reportNo || '—' }}</span></p>
        <label class="field">
          维修人
          <input v-model.trim="form.repairerName" data-test="finish-repairer" placeholder="例如：外修王师傅" />
        </label>
        <label class="field">
          结果
          <select v-model="form.result" data-test="finish-result">
            <option value="REPAIRED">已修复</option>
            <option value="UNREPAIRED">未修复</option>
          </select>
        </label>
        <label class="field">
          维修说明
          <textarea v-model.trim="form.resultDescription" rows="3" data-test="finish-description" placeholder="例如：更换电源模块"></textarea>
        </label>
        <label class="field">
          费用
          <input v-model.trim="form.cost" data-test="finish-cost" placeholder="0.00" />
        </label>
        <p v-if="formError" class="banner banner--error" data-test="finish-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="finish-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="finish-submit">提交结果</button>
        </div>
      </form>
    </div>

    <div v-if="dialog === 'detail' && pick" class="mask">
      <div class="dialog dialog--wide">
        <h3 class="dialog__title">{{ pick.reportNo }}</h3>
        <dl class="detail">
          <div><dt>资产编号</dt><dd class="mono">{{ pick.assetNo || '—' }}</dd></div>
          <div><dt>设备</dt><dd>{{ pick.deviceName }}</dd></div>
          <div><dt>故障描述</dt><dd>{{ pick.faultDescription }}</dd></div>
          <div><dt>维修人</dt><dd>{{ pick.repairerName }}</dd></div>
          <div><dt>结果</dt><dd>{{ RESULT_LABEL[pick.result] || pick.result }}</dd></div>
          <div><dt>费用</dt><dd class="mono">{{ pick.cost }}</dd></div>
          <div><dt>完结时间</dt><dd class="mono">{{ shortTime(pick.completedAt) }}</dd></div>
          <div><dt>记录人</dt><dd>{{ pick.recorder ? pick.recorder.name : '—' }}</dd></div>
          <div><dt>维修说明</dt><dd>{{ pick.resultDescription }}</dd></div>
          <div><dt>维修限制</dt><dd>{{ pick.restrictionAfter === 'RELEASED' ? '已解除' : '仍受限' }}</dd></div>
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
import { listLabOptions } from '../api/labs'
import { getRepairReport, finishRepairReport, listRepairRecords } from '../api/repairs'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { shortTimeDash as shortTime } from '../utils/format'

const RESULT_LABEL = { REPAIRED: '已修复', UNREPAIRED: '未修复' }
const route = useRoute()
const router = useRouter()

const {
  items,
  total,
  page,
  size,
  totalPages,
  errorText,
  errorCode,
  requestId,
  actionText,
  clearMessages,
  fail,
  applyPage,
  clearRows,
} = useListPage(20)
const labOptions = ref([])

const dialog = ref(null)
const pick = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({
  reportId: '',
  reportNo: '',
  repairerName: '',
  result: 'REPAIRED',
  resultDescription: '',
  cost: '0.00',
  completedAt: '',
})
const filters = reactive({ q: '', labId: '', result: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const isUser = computed(() => role.value === 'USER')
const roleHint = computed(() => {
  if (isUser.value) return '只显示本人设备的维修记录，只读'
  if (isAssetAdmin.value) return '全校实验室维修记录；完结登记在本页'
  return '全部实验室只读'
})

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
  clearMessages()
  actionText.value = ''
  const target = nextPage || page.value
  try {
    const result = await listRepairRecords({
      page: target,
      size,
      q: filters.q || undefined,
      labId: filters.labId || undefined,
      result: filters.result || undefined,
    })
    applyPage(result.data, target)
    requestId.value = result.requestId
  } catch (error) {
    clearRows()
    fail(error)
  }
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.result = ''
  reload(1)
}

async function openForm(reportId) {
  formError.value = ''
  form.reportId = String(reportId)
  form.reportNo = ''
  form.repairerName = ''
  form.result = 'REPAIRED'
  form.resultDescription = ''
  form.cost = '0.00'
  form.completedAt = ''
  dialog.value = 'form'
  try {
    const result = await getRepairReport(reportId)
    form.reportNo = result.data.reportNo
  } catch (error) {
    fail(error)
  }
}

function openDetail(row) {
  pick.value = row
  dialog.value = 'detail'
}

function goReport(row) {
  router.push({ path: '/repair-reports', query: { q: row.reportNo } })
}

async function submitForm() {
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    const body = {
      repairerName: form.repairerName,
      result: form.result,
      resultDescription: form.resultDescription,
      cost: form.cost,
    }
    await finishRepairReport(form.reportId, body, session.csrfToken)
    dialog.value = null
    await reload(1)
    actionText.value = form.result === 'REPAIRED'
      ? '已登记已修复，设备维修限制已解除'
      : '已登记未修复，设备仍受限，本期不能再次报修'
  } catch (error) {
    fail(error)
    formError.value = errorText.value + (errorCode.value ? ' · ' + errorCode.value : '')
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  await loadLabs()
  await reload(1)
  const reportId = route.query.reportId
  if (reportId) {
    if (route.query.open === 'detail') {
      let matched = items.value.find((row) => String(row.reportId) === String(reportId))
      if (!matched) {
        try {
          const reportRes = await getRepairReport(reportId)
          if (reportRes.data && reportRes.data.reportNo) {
            filters.q = reportRes.data.reportNo
            await reload(1)
            matched = items.value.find((row) => String(row.reportId) === String(reportId)) || items.value[0]
          }
        } catch (error) {
          fail(error)
        }
      }
      if (matched) openDetail(matched)
    } else {
      await openForm(reportId)
    }
  }
})
</script>