<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">耗材目录与库存（P18）</span>
        <span class="rolehint" data-test="consumable-role-hint">{{ roleHint }}</span>
      </div>
      <button v-if="isAssetAdmin" class="primary" type="button" data-test="consumable-create-open" @click="openCreate">
        新增耗材
      </button>
    </div>

    <div class="content">
      <p class="notice">
        初始库存固定为 0，数量只能通过入库产生；存在任一申请明细或出入库记录时，<strong>单位永久锁定</strong>，
        库存归零也不解锁——要换单位就另建品目，不做换算。预警口径是「库存 &lt; 阈值」，相等不预警。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          编号 / 名称 / 规格
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="S32C-C1 或 移液枪头" />
        </label>
        <label class="filters__field" v-if="!isUser">
          实验室
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          类别
          <select v-model="filters.categoryId" data-test="filter-category">
            <option value="">全部</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
          </select>
        </label>
        <label class="filters__field">
          预警
          <select v-model="filters.warning" data-test="filter-warning">
            <option value="">全部</option>
            <option value="LOW">低库存</option>
            <option value="NORMAL">正常</option>
          </select>
        </label>
        <label class="filters__field" v-if="!isUser">
          状态
          <select v-model="filters.status" data-test="filter-status">
            <option value="">全部</option>
            <option value="ENABLED">启用</option>
            <option value="DISABLED">停用</option>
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

      <table class="table" data-test="consumable-table">
        <thead>
          <tr>
            <th>耗材编号</th>
            <th>名称</th>
            <th>类别</th>
            <th>规格</th>
            <th>单位</th>
            <th>实验室</th>
            <th>库存</th>
            <th>阈值</th>
            <th>预警</th>
            <th>单位锁定</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in items" :key="row.id" :data-test="'consumable-row-' + row.code">
            <td class="mono">{{ row.code }}</td>
            <td>{{ row.name }}</td>
            <td>{{ row.categoryName }}</td>
            <td class="clamp">{{ row.specification }}</td>
            <td>{{ row.unit }}</td>
            <td>{{ row.labName }}</td>
            <td class="mono" data-test="consumable-stock">{{ row.stock }}</td>
            <td class="mono">{{ row.warningThreshold }}</td>
            <td>
              <span class="pill" :class="row.warningState === 'LOW' ? 'pill--warn' : 'pill--ok'" data-test="consumable-warning">
                {{ row.warningState === 'LOW' ? '低库存' : '正常' }}
              </span>
            </td>
            <td data-test="consumable-unit-locked">{{ row.unitLocked ? '已锁定' : '可改' }}</td>
            <td class="table__actions">
              <button class="link" data-test="consumable-detail" @click="openDetail(row)">详情</button>
              <button v-if="isAssetAdmin" class="link" data-test="consumable-edit" @click="openEdit(row)">编辑资料</button>
              <button v-if="isAssetAdmin" class="link" data-test="consumable-delete" @click="remove(row)">删除</button>
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="11" class="table__empty" data-test="consumable-empty">
              暂无目录品目或筛选无结果；管理员可新增，使用人员没有新增按钮
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="consumable-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="consumable-prev" @click="reload(page - 1)">上一页</button>
          <button class="secondary" :disabled="page >= totalPages" data-test="consumable-next" @click="reload(page + 1)">下一页</button>
        </div>
      </div>
    </div>

    <div v-if="dialog === 'form'" class="mask">
      <form class="dialog" @submit.prevent="submitForm">
        <h3 class="dialog__title">{{ form.id ? '编辑耗材资料' : '新增耗材' }}</h3>
        <p class="dialog__hint">
          初始库存 0，数量只能走出入库；有历史后单位、规格与类别都改不了，换单位请另建品目。
        </p>
        <label class="field">
          耗材编号（创建后只读）
          <input v-model.trim="form.code" data-test="form-code" :disabled="!!form.id" placeholder="最多 64 字符" />
        </label>
        <label class="field">
          耗材名称
          <input v-model.trim="form.name" data-test="form-name" />
        </label>
        <label class="field">
          耗材类别
          <select v-model="form.categoryId" data-test="form-category">
            <option value="">请选择类别</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
          </select>
        </label>
        <label class="field">
          规格
          <input v-model.trim="form.specification" data-test="form-specification" placeholder="不适用就填「通用」" />
        </label>
        <label class="field">
          计量单位
          <input v-model.trim="form.unit" data-test="form-unit" placeholder="支 / 盒 / 瓶" />
        </label>
        <label class="field">
          实验室（会话推导，不可改）
          <input :value="form.labName || '（当前实验室）'" data-test="form-lab" disabled />
        </label>
        <label class="field">
          预警阈值（非负整数）
          <input v-model.trim="form.warningThreshold" data-test="form-threshold" placeholder="0" />
        </label>
        <label class="field">
          状态
          <select v-model="form.status" data-test="form-status">
            <option value="ENABLED">启用</option>
            <option value="DISABLED">停用</option>
          </select>
        </label>
        <label class="field">
          备注
          <textarea v-model.trim="form.remark" rows="2" data-test="form-remark"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="form-error">{{ formError }}</p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="form-cancel" @click="dialog = null">取消</button>
          <button class="primary" type="submit" :disabled="submitting" data-test="form-submit">保存</button>
        </div>
      </form>
    </div>

    <div v-if="dialog === 'detail' && pick" class="mask">
      <div class="dialog dialog--wide">
        <h3 class="dialog__title">{{ pick.code }} · {{ pick.name }}</h3>
        <dl class="detail">
          <div><dt>类别</dt><dd>{{ pick.categoryName }}</dd></div>
          <div><dt>规格</dt><dd>{{ pick.specification }}</dd></div>
          <div><dt>单位</dt><dd>{{ pick.unit }}</dd></div>
          <div><dt>实验室</dt><dd>{{ pick.labName }}</dd></div>
          <div><dt>当前库存</dt><dd class="mono">{{ pick.stock }}</dd></div>
          <div><dt>预警阈值</dt><dd class="mono">{{ pick.warningThreshold }}</dd></div>
          <div><dt>预警状态</dt><dd>{{ pick.warningState === 'LOW' ? '低库存' : '正常' }}</dd></div>
          <div><dt>单位锁定</dt><dd>{{ pick.unitLocked ? '已锁定（有申请或出入库事实）' : '未锁定' }}</dd></div>
          <div><dt>状态</dt><dd>{{ pick.status === 'ENABLED' ? '启用' : '停用' }}</dd></div>
          <div><dt>备注</dt><dd>{{ pick.remark || '—' }}</dd></div>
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
import { listConsumableCategoryOptions } from '../api/catalog'
import { listLabOptions } from '../api/labs'
import { createConsumable, getConsumable, listConsumables, removeConsumable, updateConsumable } from '../api/consumables'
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
const categoryOptions = ref([])

const dialog = ref(null)
const pick = ref(null)
const submitting = ref(false)
const formError = ref('')
const form = reactive({
  id: '',
  code: '',
  name: '',
  categoryId: '',
  specification: '',
  unit: '',
  labName: '',
  warningThreshold: '0',
  status: 'ENABLED',
  remark: '',
})
const filters = reactive({ q: '', labId: '', categoryId: '', warning: '', status: '' })

const role = computed(() => (session.user && session.user.role) || '')
const isUser = computed(() => role.value === 'USER')
const isAssetAdmin = computed(() => role.value === 'ASSET_ADMIN')
const roleHint = computed(() => {
  if (isUser.value) return '全校启用实验室的公开目录；只能看，不能维护'
  if (isAssetAdmin.value) return '本实验室耗材资料与阈值；可新增、编辑、删除'
  return '全部实验室只读；不能新增或编辑'
})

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

async function loadOptions() {
  try {
    const result = await listConsumableCategoryOptions({ size: 100 })
    categoryOptions.value = result.data.items || []
  } catch (error) {
    categoryOptions.value = []
  }
  if (isUser.value) {
    return
  }
  try {
    const labs = await listLabOptions()
    labOptions.value = labs.data.items || []
  } catch (error) {
    labOptions.value = []
  }
}

async function reload(nextPage) {
  clearMessages()
  actionText.value = ''
  const target = nextPage || page.value
  try {
    const result = await listConsumables({
      page: target,
      size: size.value,
      q: filters.q || undefined,
      labId: isUser.value ? undefined : filters.labId || undefined,
      consumableCategoryId: filters.categoryId || undefined,
      warningState: filters.warning || undefined,
      status: isUser.value ? undefined : filters.status || undefined,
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
  filters.categoryId = ''
  filters.warning = ''
  filters.status = ''
  reload(1)
}

function openCreate() {
  form.id = ''
  form.code = ''
  form.name = ''
  form.categoryId = ''
  form.specification = ''
  form.unit = ''
  form.labName = ''
  form.warningThreshold = '0'
  form.status = 'ENABLED'
  form.remark = ''
  formError.value = ''
  dialog.value = 'form'
}

function openEdit(row) {
  form.id = row.id
  form.code = row.code
  form.name = row.name
  form.categoryId = String(row.consumableCategoryId)
  form.specification = row.specification
  form.unit = row.unit
  form.labName = row.labName
  form.warningThreshold = String(row.warningThreshold)
  form.status = row.status
  form.remark = row.remark || ''
  formError.value = ''
  dialog.value = 'form'
}

async function submitForm() {
  submitting.value = true
  formError.value = ''
  clearMessages()
  try {
    const payload = {
      name: form.name,
      specification: form.specification,
      unit: form.unit,
      consumableCategoryId: form.categoryId,
      warningThreshold: Number(form.warningThreshold),
      status: form.status,
      remark: form.remark || undefined,
    }
    if (form.id) {
      await updateConsumable(form.id, payload, session.csrfToken)
    } else {
      payload.code = form.code
      await createConsumable(payload, session.csrfToken)
    }
    dialog.value = null
    await reload(page.value)
    actionText.value = form.id ? '已保存资料（余额与历史快照未被覆盖）' : '已新增耗材，初始库存 0，数量请走入库'
  } catch (error) {
    fail(error)
    formError.value = errorText.value + (errorCode.value ? ' · ' + errorCode.value : '')
  } finally {
    submitting.value = false
  }
}

async function remove(row) {
  clearMessages()
  actionText.value = ''
  try {
    await removeConsumable(row.id, session.csrfToken)
    await reload(page.value)
    actionText.value = '已删除耗材并清掉从属台账'
  } catch (error) {
    fail(error)
  }
}

function openDetail(row) {
  pick.value = row
  dialog.value = 'detail'
}

onMounted(async () => {
  // 首页入口：q 命中品目；warningState=LOW 直接落进预警筛选，旧链接的 warning=low 也认。
  if (route.query.q) filters.q = String(route.query.q)
  if (route.query.warningState) filters.warning = String(route.query.warningState)
  if (!filters.warning && route.query.warning === 'low') filters.warning = 'LOW'
  await loadOptions()
  await reload(1)
  if (route.query.id) {
    // 台账页的「耗材资料」用 ?id= 直接落到该品目详情
    try {
      const { data } = await getConsumable(String(route.query.id))
      openDetail(data)
    } catch (error) {
      errorText.value = error.message
      errorCode.value = error.code
    }
  }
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
.filters__field input, .filters__field select { min-width: 160px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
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
.clamp { max-width: 180px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.link { margin-right: 8px; padding: 0; border: 0; background: none; color: #2f5fd0; font-size: 13px; cursor: pointer; }
.pill { display: inline-block; padding: 1px 8px; border-radius: 999px; font-size: 12px; background: var(--tint, #f0f0f2); }
.pill--warn { background: #fdf6ec; color: #8a5a00; }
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
.field input, .field select, .field textarea { padding: 7px 9px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; }
.detail { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 8px 18px; font-size: 13px; }
.detail dt { color: var(--muted, #606978); font-size: 12px; }
.detail dd { margin: 2px 0 0; }
</style>