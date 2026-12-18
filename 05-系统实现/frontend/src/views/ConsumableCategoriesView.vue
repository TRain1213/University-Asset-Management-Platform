<template>
  <CategoryManager title="耗材类别" prefix="cc" :api="api" />
</template>

<script setup>
import CategoryManager from '../components/CategoryManager.vue'
import * as catalog from '../api/catalog'

const api = {
  list: catalog.listConsumableCategories,
  create: catalog.createConsumableCategory,
  update: catalog.updateConsumableCategory,
  setStatus: catalog.setConsumableCategoryStatus,
  remove: catalog.removeConsumableCategory,
}
</script>
