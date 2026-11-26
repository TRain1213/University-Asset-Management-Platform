<script setup>
import { computed, ref, watch } from 'vue'
import { sampleColumns, sampleRows, sampleStatusOptions } from '../samples/sampleData'

// 可复用列表样板（S02-3）：筛选 + 分页 + 重置 + 空态。
// 数据由 rows 传入，默认取 ../samples/sampleData.js 里的样例数据，不发任何请求。
const props = defineProps({
  title: { type: String, default: '列表样板' },
  rows: { type: Array, default: () => sampleRows },
  columns: { type: Array, default: () => sampleColumns },
  pageSize: { type: Number, default: 5 },
  keywordFields: { type: Array, default: () => ['code', 'name', 'lab'] },
  statusOptions: { type: Array, default: () => sampleStatusOptions },
})

const keyword = ref('')
const status = ref('全部')
const page = ref(1)

const filtered = computed(() => {
  const kw = keyword.value.trim().toLowerCase()
  return props.rows.filter((row) => {
    const matchStatus = status.value === '全部' || row.status === status.value
    const matchKeyword = !kw || props.keywordFields.some((field) => String(row[field] || '').toLowerCase().includes(kw))
    return matchStatus && matchKeyword
  })
})

const total = computed(() => filtered.value.length)
const paged = computed(() => {
  const start = (page.value - 1) * props.pageSize
  return filtered.value.slice(start, start + props.pageSize)
})

// 条件变化后回到第一页，避免停在越界页码上看到空列表。
watch([keyword, status], () => {
  page.value = 1
})

function resetFilters() {
  keyword.value = ''
  status.value = '全部'
  page.value = 1
}

defineExpose({ resetFilters })
</script>

<template>
  <section class="sample-block">
    <header class="sample-block__head">
      <h2 class="sample-block__title">{{ title }}</h2>
      <el-tag type="info" size="small" effect="plain" data-test="sample-tag">样例数据 · 不连接后端</el-tag>
    </header>

    <div class="filters">
      <el-input
        v-model="keyword"
        data-test="kw"
        class="filters__kw"
        placeholder="按编号 / 名称 / 实验室筛选"
        clearable
      />
      <el-select v-model="status" data-test="status" class="filters__status">
        <el-option v-for="item in statusOptions" :key="item" :label="item" :value="item" />
      </el-select>
      <el-button data-test="reset" @click="resetFilters">重置</el-button>
    </div>

    <el-table :data="paged" size="small" border data-test="table" empty-text="没有符合条件的样例">
      <el-table-column
        v-for="col in columns"
        :key="col.prop"
        :prop="col.prop"
        :label="col.label"
        :width="col.width"
        :min-width="col.minWidth"
        :align="col.align || 'left'"
      />
    </el-table>

    <footer class="pager">
      <span class="pager__count" data-test="rowcount">共 {{ total }} 条 · 第 {{ page }} / {{ Math.max(1, Math.ceil(total / pageSize)) }} 页</span>
      <el-pagination
        v-model:current-page="page"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        background
        data-test="pager"
      />
    </footer>
  </section>
</template>

<style scoped>
.sample-block {
  border: 1px solid var(--line);
  border-radius: var(--radius);
  padding: 14px 16px 16px;
}

.sample-block__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.sample-block__title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--accent);
}

.filters {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.filters__kw {
  flex: 1 1 320px;
  min-width: 220px;
}

.filters__status {
  flex: 0 0 140px;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-top: 12px;
}

.pager__count {
  font-size: 12px;
  color: var(--muted);
}
</style>