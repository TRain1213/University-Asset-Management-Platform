<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">耗材入库单（P20）</span>
        <span class="rolehint" data-test="inbound-role-hint">{{ roleHint }}</span>
      </div>
      <button v-if="isAssetAdmin" class="primary" type="button" data-test="inbound-create-open" @click="openCreate">
        登记入库
      </button>
    </div>

    <div class="content">
      <p class="notice">
        本版入库单恰一行明细，登记即全额入账：<strong>单据、明细、库存增加、一条正流水</strong>在同一个事务里提交。
        单号与入库时刻由服务端生成；数量只能按品目单位填正整数，单位取品目当前值并写进快照。重复提交同一请求号只入账一次。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          入库单号
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="RK-20261126-0001" />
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
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <table class="table" data-test="inbound-table">
        <thead>
          <tr>
            <th>入库单号</th>
            <th>实验室</th>
            <th>来源</th>
            <th>品目</th>
            <th>数量</th>
            <th>办理人</th>
            <th>入库时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id" :data-test="'inbound-row-' + row.orderNo">
            <td class="mono">{{ row.orderNo }}</td>
            <td>{{ row.labNameSnapshot }}</td>
            <td class="clamp">{{ row.source }}</td>
            <td>{{ lineOf(row).consumable.name }}<span class="muted"> · {{ lineOf(row).consumable.specification }}</span></td>
            <td class="mono" data-test="inbound-quantity">{{ lineOf(row).quantity }} {{ lineOf(row).consumable.unit }}</td>
            <td>{{ row.operator.name }}</td>
            <td class="mono">{{ fmt(row.eventAt) }}</td>
            <td class="table__actions">
              <button class="link" data-test="inbound-detail" @click="openDetail(row)">详情</button>
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="8" class="table__empty" data-test="inbound-empty">
              暂无入库单；资产管理员可登记入库，使用人员看不到入库单
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="inbound-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="inbound-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="inbound-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </div>

    <div v-if="dialog === 'form'" class="mask">
      <form class="dialog" @submit.prevent="submitForm">
        <h3 class="dialog__title">登记入库</h3>
        <p class="dialog__hint">
          入库立刻加库存并生成一条正流水；一条入库单只记一个品目。数量按品目单位填正整数，
          单号与入库时刻由服务端生成。
        </p>
        <label class="field">
          品目
          <select v-model="form.consumableId" data-test="form-consumable" @change="pickUnit">
            <option value="">请选择品目</option>
            <option v-for="row in consumables" :key="row.id" :value="String(row.id)">
              {{ row.code }} · {{ row.name }}（{{ row.unit }}，库存 {{ row.stock }}）
            </option>
          </select>
        </label>
        <label class="field">
          数量（{{ form.unit || '按品目单位' }}）
          <input v-model.trim="form.quantity" data-test="form-quantity" placeholder="1" />
        </label>
        <label class="field">
          来源
          <input v-model.trim="form.source" data-test="form-source" placeholder="采购到货 / 捐赠 / 盘盈" />
        </label>
        <label class="field">
          备注
          <textarea v-model.trim="form.remark" rows="2" data-test="form-remark"></textarea>
        </label>
        <p class="dialog__hint" data-test="form-preview">
          提交后将先锁实验室与品目、重验启用与库存上限，再写头/明细/库存/流水；任一失败整笔回滚。
        </p>
        <p v-if="formError" class="banner banner--error" data-test="form-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="form-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="form-submit">提交入库</button>
        </div>
      </form>
    </div>

    <div v-if="dialog === 'detail' && pick" class="mask">
      <div class="dialog dialog--wide">
        <h3 class="dialog__title">{{ pick.orderNo }} · {{ pick.labNameSnapshot }}</h3>
        <dl class="detail">
          <div><dt>状态</dt><dd>已入账（POSTED）</dd></div>
          <div><dt>来源</dt><dd>{{ pick.source }}</dd></div>
          <div><dt>备注</dt><dd>{{ pick.remark || '—' }}</dd></div>
          <div><dt>办理人</dt><dd>{{ pick.operator.name }}</dd></div>
          <div><dt>入库时间</dt><dd class="mono">{{ fmt(pick.eventAt) }}</dd></div>
          <div><dt>明细行</dt><dd>{{ pick.items.length }} 行（本版恰一行）</dd></div>
          <div><dt>品目</dt><dd>{{ lineOf(pick).consumable.code }} · {{ lineOf(pick).consumable.name }}</dd></div>
          <div><dt>规格 / 单位</dt><dd>{{ lineOf(pick).consumable.specification }} / {{ lineOf(pick).consumable.unit }}</dd></div>
          <div><dt>数量</dt><dd class="mono">{{ lineOf(pick).quantity }}</dd></div>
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
import { useRoute } from 'vue-router'
import { ApiError } from '../api/http'
import { listConsumables } from '../api/consumables'
import { createInboundOrder, listInboundOrders } from '../api/inbound'
import { listLabOptions } from '../api/labs'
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
const actionText = ref('')
const labOptions = ref([])
const consumables = ref([])

const dialog = ref(null)
const pick = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({ consumableId: '', quantity: '1', unit: '', source: '采购到货', remark: '' })
const filters = reactive({ q: '', labId: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const isSysAdmin = computed(() => role.value === 'SYSTEM_ADMIN')
const roleHint = computed(() => (isAssetAdmin.value ? '本实验室入库单；可登记入库' : '全部实验室只读；不能登记'))

function lineOf(row) {
  return (row.items && row.items[0]) || { quantity: 0, consumable: { name: '—', code: '', specification: '', unit: '' } }
}

function fmt(iso) {
  if (!iso) return '—'
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? iso : date.toLocaleString('zh-CN', { hour12: false })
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
}

async function reload(nextPage) {
  clearMessages()
  actionText.value = ''
  const target = nextPage || page.value
  try {
    const result = await listInboundOrders({
      page: target,
      size: size.value,
      q: filters.q || undefined,
      labId: isSysAdmin.value ? filters.labId || undefined : undefined,
    })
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
  }
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  reload(1)
}

async function loadOptions() {
  if (isSysAdmin.value) {
    try {
      const labs = await listLabOptions()
      labOptions.value = labs.data.items || []
    } catch (error) {
      labOptions.value = []
    }
    return
  }
  try {
    const result = await listConsumables({ page: 1, size: 100, status: 'ENABLED' })
    consumables.value = (result.data.items || []).filter((row) => row.status === 'ENABLED')
  } catch (error) {
    consumables.value = []
  }
}

function openCreate() {
  form.consumableId = ''
  form.quantity = '1'
  form.unit = ''
  form.source = '采购到货'
  form.remark = ''
  formError.value = ''
  dialog.value = 'form'
}

function pickUnit() {
  const row = consumables.value.find((item) => String(item.id) === form.consumableId)
  form.unit = row ? row.unit : ''
}

async function submitForm() {
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    await createInboundOrder({
      source: form.source,
      remark: form.remark || undefined,
      items: [{ consumableId: form.consumableId, quantity: Number(form.quantity) }],
    }, session.csrfToken)
    dialog.value = null
    await reload(1)
    actionText.value = '已入库：库存已增加并生成一条正流水（单据、明细、库存、流水同事务提交）'
  } catch (error) {
    fail(error)
    formError.value = errorText.value + (errorCode.value ? ' · ' + errorCode.value : '')
  } finally {
    submitting.value = false
  }
}

function openDetail(row) {
  pick.value = row
  dialog.value = 'detail'
}

onMounted(async () => {
  // 首页「最近入库」的行带 q=入库单号过来，先落进 filters 再首次加载。
  if (route.query.q) filters.q = String(route.query.q)
  await loadOptions()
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
.clamp { max-width: 200px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.muted { color: var(--muted, #606978); }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.link { margin-right: 8px; padding: 0; border: 0; background: none; color: #2f5fd0; font-size: 13px; cursor: pointer; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted, #606978); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 27, 0.32); display: flex; align-items: center; justify-content: center; padding: 24px; }
.dialog { width: 460px; max-height: 88vh; overflow: auto; background: #fff; border-radius: var(--radius, 2px); padding: 18px 20px; display: grid; gap: 12px; }
.dialog--wide { width: 640px; }
.dialog__title { margin: 0; font-size: 15px; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted, #606978); line-height: 1.6; }
.dialog__actions { display: flex; justify-content: flex-end; gap: 8px; }
.field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.field input, .field select, .field textarea { padding: 7px 9px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; }
.detail { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 8px 18px; font-size: 13px; }
.detail dt { color: var(--muted, #606978); font-size: 12px; }
.detail dd { margin: 2px 0 0; }
</style>