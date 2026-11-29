<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppSideNav from './components/AppSideNav.vue'
import { session, logout } from './stores/session'

// 应用外壳：登录/注册这类整屏页面不显示侧栏，其余所有页面左侧常驻导航。
// 侧栏与右侧内容是两个滚动容器，所以侧栏不跟着页面滚动。
const route = useRoute()
const isFullScreen = computed(() => Boolean(route.meta && route.meta.guestOnly))
const userName = computed(() => (session.user && (session.user.name || session.user.username)) || '未登录')

async function onLogout() {
  await logout()
  window.location.assign('/login')
}
</script>

<template>
  <div v-if="isFullScreen" class="app-full">
    <router-view />
  </div>

  <div v-else class="app-shell">
    <AppSideNav />
    <div class="app-shell__main">
      <div class="app-user-corner">
        <router-link class="user-corner__profile" to="/profile" data-test="to-profile-foot">
          <span class="user-corner__avatar" aria-hidden="true">{{ userName.slice(0, 1).toUpperCase() }}</span>
          <span class="user-corner__name">{{ userName }}</span>
        </router-link>
        <button type="button" class="user-corner__logout" data-test="logout" @click="onLogout">
          <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4M16 17l5-5-5-5M21 12H9" />
          </svg>
          <span>退出登录</span>
        </button>
      </div>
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
  position: relative;
  flex: 1 1 auto;
  min-width: 0;
  height: 100vh;
  overflow-y: auto;
  overflow-x: hidden;
}

.app-user-corner {
  position: fixed;
  top: 0;
  right: 20px;
  height: 56px;
  z-index: 25;
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-corner__profile {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 4px 10px 4px 5px;
  border-radius: 999px;
  text-decoration: none;
  color: var(--ink);
  font-size: 12.5px;
  font-weight: 500;
  transition: background-color 0.14s ease;
}

.user-corner__profile:hover {
  background: var(--accent-soft);
  color: var(--accent);
}

.user-corner__avatar {
  display: grid;
  place-items: center;
  width: 26px;
  height: 26px;
  border-radius: 999px;
  background: var(--accent-soft);
  border: 1px solid var(--accent-border);
  color: var(--accent);
  font-size: 11.5px;
  font-weight: 700;
}

.user-corner__name {
  max-width: 110px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-corner__logout {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 30px;
  padding: 0 10px;
  border: 1px solid var(--line);
  border-radius: var(--radius-sm);
  background: var(--surface);
  font-size: 12px;
  color: var(--ink-2);
  cursor: pointer;
  font-family: inherit;
  transition: background-color 0.14s ease, color 0.14s ease, border-color 0.14s ease;
}

.user-corner__logout:hover {
  background: var(--err-bg);
  color: var(--err-text);
  border-color: var(--err-border);
}
</style>