<template>
  <div class="frame">
    <div class="topbar">
      <div class="topbar__left">
        <span class="topbar__title">耗材台账</span>
        <span class="rolehint" data-test="ledger-consumable-role-hint">{{ roleHint }}</span>
      </div>
    </div>

    <div class="content">
      <form class="filters" @submit.prevent="reload(1)">
        <label class="filters__field">
          耗材编号 / 名称
          <input v-model.trim="filters.q" data-test="filter-q" placeholder="耗材编号或名称" />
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
          <button class="secondary" type="button" :disabled="!items.length" data-test="export-excel" @click="exportExcel">导出本页 CSV</button>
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

      <AppPagination :page="page" :total="total" :size="size" test-prefix="ledger-consumable" @change="reload" />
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
import { useListPage } from '../composables/useListPage'
import { formatDateTime as timeText } from '../utils/format'
import { exportToExcelCsv } from '../utils/exportCsv'

function exportExcel() {
  exportToExcelCsv(
    '耗材台账',
    ['耗材编号', '耗材名称', '规格', '单位', '实验室', '当前库存', '责任人', '台账备注', '维护时间'],
    items.value.map((row) => [
      row.consumable?.code || '',
      row.consumable?.name || '',
      row.consumable?.specification || '',
      row.consumable?.unit || '',
      row.consumable?.labName || '',
      row.consumable?.stock ?? '',
      row.keeper?.name || '',
      row.remark || '',
      row.updatedAt ? timeText(row.updatedAt) : '',
    ]),
  )
}

const route = useRoute()
const {
  items,
  total,
  page,
  totalPages,
  size,
  errorText,
  errorCode,
  requestId,
  actionText,
  clearMessages,
  applyPage,
} = useListPage(20)
const filters = reactive({ q: '', labId: '', categoryId: '' })
const labOptions = ref([])
const categoryOptions = ref([])
const keeperOptions = ref([])
const dialog = ref(false)
const form = reactive({ id: null, code: '', name: '', keeperId: '', note: '' })
const formError = ref('')
const formCode = ref('')
const saving = ref(false)
const reconcil = ref({})
const reconSummary = ref('')
const onlyMismatched = ref(false)
const visibleItems = computed(() => (onlyMismatched.value
  ? items.value.filter((row) => reconcil.value[String(row.consumableId)] && reconcil.value[String(row.consumableId)].matched === false)
  : items.value))

const isAssetAdmin = computed(() => session.user && session.user.role === 'ASSET_ADMIN')
const isSystemAdmin = computed(() => false)
const roleHint = computed(() =>
  isAssetAdmin.value ? '可维护全校实验室台账' : isSystemAdmin.value ? '系统管理员：全量只读' : '使用人员无台账权限',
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

async function reload(next = page.value) {
  clearMessages(true)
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
    applyPage(data, next)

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