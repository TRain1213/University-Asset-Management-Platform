<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">耗材台账（P25）</span>
        <span class="rolehint" data-test="ledger-consumable-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <p class="notice">
        台账<strong>不存第二套库存</strong>：这里的库存是耗材品目的当前余额，流水另在「库存流水」页。这一页只改
        <strong>责任人</strong>与<strong>台账备注</strong>，改库存的唯一入口是入库与发放。<br />
        核对口径：<strong>历史流水净变动 = SUM(数量变动)</strong>（不是流水条数），
        <strong>差额 = 当前库存 − 净变动</strong>；相等才显示「一致」，不一致<strong>只提示核查</strong>，
        不自动改余额、不提供冲正。
      </p>

      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          耗材编号 / 名称
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="S37C-C1 或 移液枪头" />
        </label>
        <label class="filters__field">
          实验室
          <select v-model="filters.labId" data-test="filter-lab">
            <option value="">全部</option>
            <option v-for="lab in labOptions" :key="lab.id" :value="String(lab.id)">{{ lab.name }}</option>
          </select>
        </label>
        <label class="filters__field">
          耗材类别
          <select v-model="filters.categoryId" data-test="filter-category">
            <option value="">全部</option>
            <option v-for="category in categoryOptions" :key="category.id" :value="String(category.id)">
              {{ category.name }}
            </option>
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
      <p v-if="reconSummary" class="reconbar" data-test="ledger-consumable-summary">
        {{ reconSummary }}
        <label class="reconbar__toggle">
          <input v-model="onlyMismatched" type="checkbox" data-test="ledger-consumable-only-bad" />
          只看本页不一致
        </label>
      </p>

      <table class="table" data-test="ledger-consumable-table">
        <thead>
          <tr>
            <th>耗材编号</th>
            <th>耗材名称</th>
            <th>规格</th>
            <th>单位</th>
            <th>实验室</th>
            <th>当前库存</th>
            <th>历史流水净变动</th>
            <th>库存与净流水差额</th>
            <th>核对结果</th>
            <th>责任人</th>
            <th>台账备注</th>
            <th>维护时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in visibleItems" :key="row.id" :data-test="'ledger-consumable-row-' + row.consumable.code">
            <td class="mono">{{ row.consumable.code }}</td>
            <td>{{ row.consumable.name }}</td>
            <td class="clamp">{{ row.consumable.specification }}</td>
            <td>{{ row.consumable.unit }}</td>
            <td>{{ row.consumable.labName }}</td>
            <td class="mono" data-test="ledger-consumable-stock">{{ row.consumable.stock }}</td>
            <td class="mono" data-test="ledger-consumable-net">{{ netText(row) }}</td>
            <td class="mono" data-test="ledger-consumable-diff">{{ diffText(row) }}</td>
            <td>
              <span class="pill" :class="reconClass(row)" data-test="ledger-consumable-recon">{{ reconText(row) }}</span>
            </td>
            <td data-test="ledger-consumable-keeper">{{ row.keeper ? row.keeper.name : '未维护' }}</td>
            <td class="clamp" data-test="ledger-consumable-remark">{{ row.remark || '未维护' }}</td>
            <td class="mono">{{ timeText(row.updatedAt) }}</td>
            <td class="table__actions">
              <button v-if="isAssetAdmin" class="link" data-test="ledger-consumable-maintain" @click="openForm(row)">
                维护责任人与备注
              </button>
              <router-link class="link" :to="'/stock-records?q=' + row.consumable.code" data-test="ledger-consumable-records">
                该品目流水
              </router-link>
              <router-link class="link" :to="'/consumables?id=' + row.consumableId" data-test="ledger-consumable-open">
                耗材资料
              </router-link>
            </td>
          </tr>
          <tr v-if="!items.length">
            <td colspan="13" class="table__empty" data-test="ledger-consumable-empty">
              暂无耗材台账或筛选无结果；台账随耗材建档自动创建，未填责任人时显示「未维护」
            </td>
          </tr>
        </tbody>
      </table>

      <div class="pager">
        <span data-test="ledger-consumable-total">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages || 1 }} 页</span>
        <div class="pager__buttons">
          <button class="secondary" :disabled="page <= 1" data-test="ledger-consumable-prev" @click="reload(page - 1)">
            上一页
          </button>
          <button
            class="secondary"
            :disabled="page >= totalPages"
            data-test="ledger-consumable-next"
            @click="reload(page + 1)"
          >
            下一页
          </button>
        </div>
      </div>
    </div>

    <div v-if="dialog" class="mask">
      <form class="dialog" @submit.prevent="submitForm">
        <h3 class="dialog__title">维护耗材台账</h3>
        <p class="dialog__hint">台账没有第二套库存；差异只能提示，不改余额，不提供冲正。</p>
        <dl class="detail">
          <div><dt>耗材编号</dt><dd class="mono">{{ form.code }}</dd></div>
          <div><dt>耗材名称</dt><dd>{{ form.name }}</dd></div>
        </dl>
        <label class="field">
          责任人（可不指定）
          <select v-model="form.keeperId" data-test="ledger-keeper">
            <option value="">不指定</option>
            <option v-for="user in keeperOptions" :key="user.id" :value="String(user.id)">
              {{ user.name }}
            </option>
          </select>
        </label>
        <label class="field">
          台账备注（可空，最多 500 字）
          <textarea v-model="form.note" rows="3" maxlength="500" data-test="ledger-note"></textarea>
        </label>
        <p v-if="formError" class="banner banner--error" data-test="ledger-form-error">
          {{ formError }}<span v-if="formCode"> · {{ formCode }}</span>
        </p>
        <div class="dialog__actions">
          <button class="secondary" type="button" data-test="ledger-cancel" @click="dialog = false">取消</button>
          <button class="primary" type="submit" data-test="ledger-submit" :disabled="saving">
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { listLedgerEntries, updateLedgerEntry } from '../api/ledger'
import { listStockReconciliations } from '../api/reconciliations'
import { listLabOptions } from '../api/labs'
import { listUserOptions } from '../api/users'
import { listConsumableCategoryOptions } from '../api/catalog'
import { session } from '../stores/session'

const route = useRoute()
const items = ref([])
const total = ref(0)
const page = ref(1)
const totalPages = ref(0)
const size = 20
const filters = reactive({ q: '', labId: '', categoryId: '' })
const labOptions = ref([])
const categoryOptions = ref([])
const keeperOptions = ref([])
const dialog = ref(false)
const form = reactive({ id: null, code: '', name: '', keeperId: '', note: '' })
const formError = ref('')
const formCode = ref('')
const saving = ref(false)
const errorText = ref('')
const errorCode = ref('')
const requestId = ref('')
const actionText = ref('')
const reconcil = ref({})
const reconSummary = ref('')
const onlyMismatched = ref(false)
const visibleItems = computed(() => (onlyMismatched.value
  ? items.value.filter((row) => reconcil.value[String(row.consumableId)] && reconcil.value[String(row.consumableId)].matched === false)
  : items.value))

const isAssetAdmin = computed(() => session.user && session.user.role === 'ASSET_ADMIN')
const isSystemAdmin = computed(() => session.user && session.user.role === 'SYSTEM_ADMIN')
const roleHint = computed(() =>
  isAssetAdmin.value ? '资产管理员：本实验室可维护' : isSystemAdmin.value ? '系统管理员：全量只读' : '使用人员无台账权限',
)

function reconOf(row) {
  return reconcil.value[String(row.consumableId)] || null
}

function netText(row) {
  const hit = reconOf(row)
  return hit ? String(hit.ledgerNetChange) : '未取到'
}

function diffText(row) {
  const hit = reconOf(row)
  return hit ? String(hit.difference) : '—'
}

function reconText(row) {
  const hit = reconOf(row)
  if (!hit) return '未取到'
  return hit.matched ? '一致' : '不一致'
}

function reconClass(row) {
  const hit = reconOf(row)
  if (!hit) return ''
  return hit.matched ? 'pill--ok' : 'pill--warn'
}

function timeText(value) {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', { hour12: false })
}

function clearMessages() {
  errorText.value = ''
  errorCode.value = ''
  requestId.value = ''
  actionText.value = ''
}

async function reload(next = page.value) {
  clearMessages()
  try {
    const [ledger, recon] = await Promise.all([
      listLedgerEntries({
        page: next,
        size,
        q: filters.q,
        labId: filters.labId,
        assetType: 'CONSUMABLE',
        categoryId: filters.categoryId,
      }),
      // 核对接口只认 page/size/q/labId/consumableId/matched，没有类别参数：取一页 100 条建映射，
      // 页面行按 consumableId 对上；对不上就显示「未取到」，不假装一致。
      listStockReconciliations({ page: 1, size: 100, q: filters.q, labId: filters.labId }).catch(() => null),
    ])
    const data = ledger.data
    items.value = data.items
    total.value = data.total
    page.value = data.page
    totalPages.value = data.totalPages

    const map = {}
    const reconRows = recon && recon.data ? recon.data.items : []
    reconRows.forEach((row) => { map[String(row.consumableId)] = row })
    reconcil.value = map
    if (!recon || !recon.data) {
      reconSummary.value = '核对结果未取到（接口失败或超时）：本页只显示库存，不显示一致/不一致'
    } else {
      const known = data.items.filter((row) => map[String(row.consumableId)])
      const bad = known.filter((row) => map[String(row.consumableId)].matched === false)
      reconSummary.value = '本页核对：' + known.length + ' 条可取核对，'
        + bad.length + ' 条不一致（不一致只提示核查，不改库存）'
        + (reconRows.length >= 100 ? '；核对映射上限 100 条，超出部分显示「未取到」' : '')
    }
  } catch (error) {
    errorText.value = error.message
    errorCode.value = error.code
    requestId.value = error.requestId
  }
}

function resetFilters() {
  filters.q = ''
  filters.labId = ''
  filters.categoryId = ''
  reload(1)
}

async function openForm(row) {
  form.id = row.id
  form.code = row.consumable.code
  form.name = row.consumable.name
  form.keeperId = row.keeper ? String(row.keeper.userId) : ''
  form.note = row.remark || ''
  formError.value = ''
  formCode.value = ''
  dialog.value = true
  if (!keeperOptions.value.length) {
    try {
      const { data } = await listUserOptions({ labId: row.labId })
      keeperOptions.value = data.items || []
    } catch (error) {
      formError.value = '责任人候选加载失败：' + error.message
      formCode.value = error.code
    }
  }
}

async function submitForm() {
  saving.value = true
  formError.value = ''
  formCode.value = ''
  try {
    await updateLedgerEntry(
      form.id,
      { keeperId: form.keeperId || null, remark: form.note.trim() || null },
      session.csrfToken,
    )
    dialog.value = false
    await reload(page.value)
    actionText.value = '已保存台账：' + form.code + '（库存未变，改库存请走入库或发放）'
  } catch (error) {
    formError.value = error.message
    formCode.value = error.code
  } finally {
    saving.value = false
  }
}

onMounted(async () => {
  if (route.query.q) filters.q = String(route.query.q)
  try {
    const [labs, categories] = await Promise.all([listLabOptions(), listConsumableCategoryOptions()])
    labOptions.value = labs.data.items || []
    categoryOptions.value = categories.data.items || []
  } catch {
    // 下拉加载失败不影响列表本身
  }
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
.filters__field input, .filters__field select { min-width: 160px; padding: 6px 8px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; background: #fff; }
.filters__actions { display: flex; gap: 8px; }
.primary { padding: 7px 14px; border: 1px solid var(--accent, #353841); background: var(--accent, #353841); color: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.secondary { padding: 7px 14px; border: 1px solid var(--line, #e8ebf0); background: #fff; border-radius: var(--radius, 2px); font-size: 13px; cursor: pointer; }
.banner { margin: 0; padding: 8px 12px; border-radius: var(--radius, 2px); font-size: 13px; }
.banner--error { background: #fdf2f2; color: #a12622; }
.banner--ok { background: #f1f8f2; color: #1f6b3a; }
.reconbar { margin: 0; display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 8px 12px; background: #fbfbfc; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 12px; color: var(--muted, #606978); }
.reconbar__toggle { display: flex; align-items: center; gap: 6px; cursor: pointer; }
.banner__rid { margin-left: 8px; color: var(--muted, #606978); }
.table { width: 100%; border-collapse: collapse; font-size: 13px; }
.table th, .table td { padding: 8px 10px; border-bottom: 1px solid var(--line, #e8ebf0); text-align: left; vertical-align: middle; }
.table th { background: var(--tint, #f0f0f2); font-weight: 600; font-size: 12px; color: var(--muted, #606978); }
.table__actions { white-space: nowrap; }
.table__empty { text-align: center; color: var(--muted, #606978); padding: 24px 0; }
.clamp { max-width: 160px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.link { margin-right: 8px; padding: 0; border: 0; background: none; color: #2f5fd0; font-size: 13px; cursor: pointer; text-decoration: none; }
.pager { display: flex; align-items: center; justify-content: space-between; font-size: 12px; color: var(--muted, #606978); }
.pager__buttons { display: flex; gap: 8px; }
.mask { position: fixed; inset: 0; background: rgba(20, 22, 27, 0.32); display: flex; align-items: center; justify-content: center; padding: 24px; }
.dialog { width: 460px; max-height: 88vh; overflow: auto; background: #fff; border-radius: var(--radius, 2px); padding: 18px 20px; display: grid; gap: 12px; }
.dialog__title { margin: 0; font-size: 15px; }
.dialog__hint { margin: 0; font-size: 12px; color: var(--muted, #606978); line-height: 1.6; }
.dialog__actions { display: flex; justify-content: flex-end; gap: 8px; }
.field { display: grid; gap: 4px; font-size: 12px; color: var(--muted, #606978); }
.field input, .field select, .field textarea { padding: 7px 9px; border: 1px solid var(--line, #e8ebf0); border-radius: var(--radius, 2px); font-size: 13px; }
.detail { margin: 0; display: grid; grid-template-columns: 1fr 1fr; gap: 8px 18px; font-size: 13px; }
.detail dt { color: var(--muted, #606978); font-size: 12px; }
.detail dd { margin: 2px 0 0; }
</style>