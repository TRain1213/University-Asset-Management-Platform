<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">耗材入库单</span>
        <span class="rolehint" data-test="inbound-role-hint">{{ roleHint }}</span>
      </div>
</div>

    <div class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          入库单号
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="RK-20261126-0001" />
        </label>
        <label class="filters__field" v-if="isAssetAdmin">
          实验室
          <OptionSelect v-model="filters.labId" data-test="filter-lab" :options="labOptions" label="实验室" placeholder="全部" />
        </label>
        <div class="filters__actions">
          <button class="primary" type="submit" data-test="filter-submit">查询</button>
          <button class="secondary" type="button" data-test="filter-reset" @click="resetFilters">重置</button>
        </div>
              <div class="filters__end">
          <button v-if="isAssetAdmin" class="primary" type="button" data-test="inbound-create-open" @click="openCreate">登记入库</button>
        </div>
      </form>

      <p v-if="errorText" class="banner banner--error" data-test="page-error">
        {{ errorText }}<span v-if="errorCode"> · {{ errorCode }}</span>
        <span v-if="requestId" class="banner__rid">请求号 {{ requestId }}</span>
      </p>
      <p v-if="actionText" class="banner banner--ok" data-test="page-action">{{ actionText }}</p>

      <div class="table-scroll" tabindex="0">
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
      </div>

      <AppPagination :page="page" :total="total" :size="size" test-prefix="inbound" @change="reload" />
    </div>

    <div v-if="dialog === 'form'" class="mask">
      <form class="dialog" @submit.prevent="submitForm">
        <h3 class="dialog__title">登记入库</h3>
        <p class="dialog__hint">
          入库立刻加库存并生成一条正流水；一条入库单只记一个品目。数量按品目单位填正整数，
          单号与入库时刻由服务端生成。
        </p>
        <ConsumableSelector v-model="form.consumableId" test-id="form-consumable" @select="form.unit = $event?.unit || ''" />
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
import { quantityError, textError } from '../utils/formValidation'
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ApiError } from '../api/http'
import { errorTextOf } from '../api/errors'
import ConsumableSelector from '../components/ConsumableSelector.vue'
import { createInboundOrder, listInboundOrders } from '../api/inbound'
import { listLabOptions } from '../api/labs'
import { session } from '../stores/session'
import { useListPage } from '../composables/useListPage'
import { formatDateTime as fmt } from '../utils/format'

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
const form = reactive({ consumableId: '', quantity: '1', unit: '', source: '采购到货', remark: '' })
const filters = reactive({ q: '', labId: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')

const roleHint = computed(() => (isAssetAdmin.value ? '全校实验室入库单；可登记入库' : '全部实验室只读；不能登记'))

function lineOf(row) {
  return (row.items && row.items[0]) || { quantity: 0, consumable: { name: '—', code: '', specification: '', unit: '' } }
}

async function reload(nextPage) {
  clearMessages(true)
  const target = nextPage || page.value
  try {
    const result = await listInboundOrders({
      page: target,
      size,
      q: filters.q || undefined,
      labId: isAssetAdmin.value ? filters.labId || undefined : undefined,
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
  reload(1)
}

async function loadOptions() {
  if (isAssetAdmin.value) {
    try {
      const labs = await listLabOptions()
      labOptions.value = labs.data.items || []
    } catch (error) {
      labOptions.value = []
    }
    return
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



async function submitForm() {
  if (!form.consumableId) {
    formError.value = '请先选择入库品目'
    return
  }
  formError.value = quantityError(form.quantity) || textError(form.source, '入库来源', 200)
  if (!formError.value && form.remark.length > 500) formError.value = '备注不能超过 500 个字符'
  if (formError.value || submitting.value) return
  submitting.value = true
  clearMessages()
  try {
    await createInboundOrder({
      source: form.source,
      remark: form.remark || undefined,
      items: [{ consumableId: form.consumableId, quantity: Number(form.quantity) }],
    }, session.csrfToken)
    dialog.value = null
    await reload(1)
    actionText.value = '入库成功，库存已更新，可在库存流水中查看。'
  } catch (error) {
    fail(error)
    formError.value = errorTextOf(error)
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