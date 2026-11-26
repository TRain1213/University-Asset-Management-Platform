<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppSideNav from './components/AppSideNav.vue'

// 应用外壳：登录/注册这类整屏页面不显示侧栏，其余所有页面左侧常驻导航。
// 侧栏与右侧内容是两个滚动容器，所以侧栏不跟着页面滚动。
const route = useRoute()
const isFullScreen = computed(() => Boolean(route.meta && route.meta.guestOnly))
</script>

<template>
  <div v-if="isFullScreen" class="app-full">
    <router-view />
  </div>

  <div v-else class="app-shell">
    <AppSideNav />
    <div class="app-shell__main">
      <router-view />
    </div>
  </div>
</template>

<style scoped>
.app-full {
  height: 100vh;
  overflow-y: auto;
}

.app-shell {
  display: flex;
  height: 100vh;
  overflow: hidden;
}

.app-shell__main {
  flex: 1 1 auto;
  min-width: 0;
  height: 100vh;
  overflow-y: auto;
  overflow-x: hidden;
}
</style>