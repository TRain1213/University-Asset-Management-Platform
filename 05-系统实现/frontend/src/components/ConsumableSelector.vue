<template>
  <section class="selector" aria-label="选择耗材">
    <div class="search">
      <input v-model.trim="query" aria-label="搜索耗材" placeholder="编号、名称或规格" @keydown.enter.prevent="load(1)" />
      <button type="button" class="secondary" @click="load(1)">查询</button>
      <button type="button" class="secondary" @click="query = ''; load(1)">重置</button>
    </div>
    <label class="field">
      <span>耗材品目</span>
      <select :value="modelValue" :data-test="testId" :disabled="busy" @change="choose($event.target.value)">
        <option value="">{{ busy ? '加载中…' : '请选择品目' }}</option>
        <option v-for="row in options" :key="row.id" :value="String(row.id)">
          {{ row.code }} · {{ row.name }} {{ row.specification }} · {{ row.labName }} · 库存 {{ row.stock }} {{ row.unit }}
        </option>
      </select>
    </label>
    <p v-if="error" role="alert">{{ error }}</p>
    <p v-else-if="!busy && !total" class="muted">未找到可用耗材，请调整查询条件。</p>
    <AppPagination v-if="total > 20" :page="page" :total="total" :test-prefix="testId" @change="load" />
  </section>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { errorTextOf } from '../api/errors'
import { listConsumables } from '../api/consumables'

defineProps({ modelValue: String, testId: String })
const emit = defineEmits(['update:modelValue', 'select'])
const query = ref('')
const options = ref([])
const page = ref(1)
const total = ref(0)
const busy = ref(false)
const error = ref('')
let sequence = 0

function choose(id) {
  emit('update:modelValue', id)
  emit('select', options.value.find(row => String(row.id) === id))
}

async function load(target) {
  const current = ++sequence
  busy.value = true
  error.value = ''
  choose('')
  try {
    const { data } = await listConsumables({ q: query.value, page: target, size: 20, status: 'ENABLED' })
    if (current !== sequence) return
    options.value = data.items
    total.value = data.total
    page.value = target
  } catch (e) {
    if (current !== sequence) return
    options.value = []
    total.value = 0
    error.value = errorTextOf(e)
  } finally {
    if (current === sequence) busy.value = false
  }
}
onMounted(() => load(1))
</script>

<style scoped>
.selector { display: grid; gap: 10px; min-width: 0; }
.search { display: flex; gap: 8px; }
.search input { flex: 1; min-width: 0; }
select { width: 100%; min-width: 0; }
</style>
