<template>
  <CategoryManager title="设备类别" prefix="dc" :api="api" />
</template>

<script setup>
import CategoryManager from '../components/CategoryManager.vue'
import * as catalog from '../api/catalog'

const api = {
  list: catalog.listDeviceCategories,
  create: catalog.createDeviceCategory,
  update: catalog.updateDeviceCategory,
  setStatus: catalog.setDeviceCategoryStatus,
  remove: catalog.removeDeviceCategory,
}
</script>
