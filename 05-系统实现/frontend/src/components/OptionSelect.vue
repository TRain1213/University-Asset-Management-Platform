<template>
  <span class="option-select" :class="{ searchable: options.length > limit && !disabled }" @keydown.esc="expanded = false">
    <button v-if="options.length > limit && !disabled" type="button" class="option-search" :aria-expanded="expanded"
      :aria-label="(expanded ? '关闭搜索' : '搜索') + label" @click="toggleSearch">
      <svg aria-hidden="true" width="16" height="16" viewBox="0 0 20 20" stroke="currentColor" stroke-width="1.7" fill="none">
        <path v-if="expanded" d="M4 4l12 12M16 4 4 16" />
        <g v-else><circle cx="8" cy="8" r="5.5" /><path d="M12 12l5 5" /></g>
      </svg>
    </button>
    <input v-if="expanded" ref="searchBox" v-model.trim="query" type="search"
      :placeholder="'搜索' + label" :aria-label="'搜索' + label" @keydown.enter.prevent />
    <select v-bind="$attrs" v-model="value" :disabled="disabled">
      <option value="">{{ placeholder }}</option>
      <option v-for="row in visible" :key="row.id" :value="String(row.id)">{{ caption(row) }}</option>
    </select>
    <span v-if="query && !matches.length" class="muted" role="status">未找到匹配项</span>
    <span v-if="expanded && matches.length > limit" class="option-pages">
      <button type="button" :disabled="page === 1" @click="page--">上一页</button>
      <span>{{ page }} / {{ pages }}</span>
      <button type="button" :disabled="page >= pages" @click="page++">下一页</button>
    </span>
  </span>
</template>

<script setup>
import { computed, nextTick, ref, watch } from 'vue'

defineOptions({ inheritAttrs: false })
const props = defineProps({
  options: { type: Array, required: true },
  label: String,
  placeholder: String,
  disabled: Boolean,
  categories: Array,
})
const value = defineModel()
const query = ref('')
const expanded = ref(false)
const searchBox = ref(null)
async function toggleSearch() {
  expanded.value = !expanded.value
  await nextTick()
  searchBox.value?.focus()
}
watch(expanded, open => { if (!open) query.value = '' })
const page = ref(1)
const limit = 20
const names = computed(() => new Map((props.categories || []).map(row => [String(row.id), row.name])))
function caption(row) {
  const category = names.value.get(String(row.deviceCategoryId))
  return category ? row.name + '（' + category + '）' : row.name
}
const matches = computed(() => props.options.filter(row =>
  caption(row).toLowerCase().includes(query.value.toLowerCase())))
const pages = computed(() => Math.ceil(matches.value.length / limit))
const visible = computed(() => {
  if (!expanded.value) return props.options
  const chunk = matches.value.slice((page.value - 1) * limit, page.value * limit)
  const current = props.options.find(row => String(row.id) === String(value.value))
  if (current && !chunk.includes(current)) chunk.unshift(current)
  return chunk
})
watch([query, () => props.options], () => { page.value = 1 })
watch(value, () => { expanded.value = false })
</script>

<style scoped>
.option-select { display: grid; min-width: 0; gap: 5px; }
.option-select select, .option-select input { width: 100%; min-width: 0; }
.option-pages { display: flex; align-items: center; justify-content: space-between; font-size: 12px; }
.option-pages button { background: none; border: 0; color: inherit; padding: 3px; cursor: pointer; }
.option-pages button:disabled { opacity: .45; cursor: default; }
.searchable { grid-template-columns: minmax(0, 1fr) 34px; }
.option-search { grid-area: 1 / 2; border: 1px solid var(--line); background: var(--surface-alt); color: var(--accent); border-radius: var(--radius-sm); display: grid; place-items: center; cursor: pointer; }
.option-search:hover, .option-search[aria-expanded=true] { background: var(--accent-soft); border-color: var(--accent); }
.searchable select { grid-area: 1 / 1; }
.searchable input, .option-pages, .muted { grid-column: 1 / -1; }
</style>
