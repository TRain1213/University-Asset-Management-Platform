<template>
  <div class="pager">
    <span :data-test="testPrefix ? `${testPrefix}-total` : undefined">共 {{ total }} 条 · 第 {{ page }} / {{ totalPages }} 页<slot /></span>
    <div class="pager__buttons">
      <button
        type="button"
        class="secondary"
        :disabled="page <= 1"
        :data-test="testPrefix ? `${testPrefix}-prev` : undefined"
        @click="$emit('change', page - 1)"
      >
        上一页
      </button>
      <button
        type="button"
        class="secondary"
        :disabled="page >= totalPages"
        :data-test="testPrefix ? `${testPrefix}-next` : undefined"
        @click="$emit('change', page + 1)"
      >
        下一页
      </button>
    </div>
  </div>
</template>

<script setup>
import { computed } from 'vue'

const props = defineProps({
  page: { type: Number, required: true },
  total: { type: Number, required: true },
  size: { type: Number, default: 20 },
  testPrefix: { type: String, default: '' },
})
defineEmits(['change'])

const totalPages = computed(() => Math.max(1, Math.ceil((props.total || 0) / props.size)))
</script>
