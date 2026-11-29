<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ensureSession, session } from '../stores/session'
import { buildNavGroups } from '../utils/navMenu'

// 全局左侧导航：所有业务页面共用，路由切换时它不动。
const route = useRoute()
const router = useRouter()

const role = computed(() => (session.user && session.user.role) || '')
const isAdmin = computed(() => role.value === 'SYSTEM_ADMIN' || role.value === 'ASSET_ADMIN')
const roleLabel = computed(() => (isAdmin.value ? '管理员' : role.value === 'USER' ? '使用人员' : ''))
const homePath = computed(() => (isAdmin.value ? '/home/system' : '/home/user'))
const allGroups = computed(() => buildNavGroups(role.value, homePath.value))

const openKeys = ref([])

function ownerKeyOf(path) {
  const owner = allGroups.value.find((group) => group.items.some((item) => path === item.to || path.startsWith(item.to + '/')))
  return owner && owner.key
}

watch(
  () => route.path,
  (path) => {
    const key = ownerKeyOf(path)
    if (key && !openKeys.value.includes(key)) openKeys.value = [...openKeys.value, key]
  },
  { immediate: true },
)

watch(role, (value) => {
  if (!value) return
  const key = ownerKeyOf(route.path)
  if (key && !openKeys.value.includes(key)) openKeys.value = [...openKeys.value, key]
})

function toggleGroup(key) {
  openKeys.value = openKeys.value.includes(key) ? openKeys.value.filter((k) => k !== key) : [...openKeys.value, key]
}

function isOpen(key) {
  return openKeys.value.includes(key)
}

function isActive(to) {
  return route.path === to || route.path.startsWith(to + '/')
}

function goAddLab() {
  router.push({ path: '/labs', query: { create: String(Date.now()) } })
}

onMounted(() => {
  ensureSession().catch(() => {})
})
</script>

<template>
  <aside class="rail">
    <div class="rail__brand">
      <div class="rail__logo" aria-hidden="true">
        <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
          <path d="M9 3h6M10 3v5.4L5.2 17a2 2 0 0 0 1.7 3h10.2a2 2 0 0 0 1.7-3L14 8.4V3" />
          <path d="M7.5 14h9" />
        </svg>
      </div>
      <div class="rail__brand-text">
        <span class="rail__title">实验室资产管控</span>
        <span class="rail__sub" v-text="roleLabel || '未登录'"></span>
      </div>
    </div>

    <nav class="rail__nav">
      <router-link class="nav-item nav-item--home" :class="{ 'is-active': route.path === '/' }" to="/" data-test="to-overview">
        <span class="nav-item__left">
          <svg class="nav-item__icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
            <path d="M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1v-9.5Z" />
          </svg>
          <span>工作台首页</span>
        </span>
      </router-link>

      <div v-for="group in allGroups" :key="group.key" class="nav-group">
        <button
          type="button"
          class="nav-item nav-item--group"
          :class="{ 'is-open': isOpen(group.key), 'is-active': group.items.some((i) => isActive(i.to)) }"
          :data-test="'group-' + group.key"
          @click="toggleGroup(group.key)"
        >
          <span class="nav-item__left">
            <svg class="nav-item__icon" viewBox="0 0 24 24" fill="currentColor">
              <path :d="group.icon" />
            </svg>
            <span v-text="group.label"></span>
          </span>
          <svg class="nav-item__caret" :class="{ 'is-rotated': isOpen(group.key) }" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round">
            <path d="M6 4l4 4-4 4" />
          </svg>
        </button>
        <div v-show="isOpen(group.key)" class="nav-children">
          <router-link
            v-for="item in group.items"
            :key="item.to"
            class="nav-child"
            :class="{ 'is-active': isActive(item.to) }"
            :to="item.to"
            :data-test="item.test"
          >
            <span class="nav-child__dot" aria-hidden="true"></span>
            <span v-text="item.label"></span>
          </router-link>
        </div>
      </div>
    </nav>
  </aside>
</template>

<style scoped>
.rail {
  width: var(--rail);
  flex: 0 0 var(--rail);
  height: 100vh;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border-right: 1px solid var(--line);
  background: var(--surface);
}

.rail__brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 56px;
  flex: 0 0 56px;
  padding: 0 16px;
  border-bottom: 1px solid var(--line);
}

.rail__logo {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  border-radius: var(--radius);
  background: var(--accent);
  color: #ffffff;
  box-shadow: 0 2px 6px rgba(15, 118, 110, 0.25);
}

.rail__brand-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.rail__title {
  font-size: 13.5px;
  font-weight: 700;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.rail__sub {
  font-size: 11px;
  color: var(--accent);
  font-weight: 500;
}

.rail__nav {
  flex: 1;
  padding: 10px 8px;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: none;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.rail__nav::-webkit-scrollbar {
  width: 0;
  height: 0;
}

.nav-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: 13px;
  font-weight: 500;
  color: var(--ink-2);
  text-align: left;
  text-decoration: none;
  cursor: pointer;
  font-family: inherit;
  transition: background-color 0.14s ease, color 0.14s ease;
}

.nav-item:hover {
  background: var(--surface-alt);
  color: var(--ink);
}

.nav-item.is-active {
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 600;
}

.nav-item__left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.nav-item__icon {
  width: 15px;
  height: 15px;
  flex: 0 0 15px;
  opacity: 0.78;
}

.nav-item.is-active .nav-item__icon {
  opacity: 1;
}

.nav-item__caret {
  width: 14px;
  height: 14px;
  flex: 0 0 14px;
  color: var(--muted);
  transition: transform 0.16s ease;
}

.nav-item__caret.is-rotated {
  transform: rotate(90deg);
}

.nav-children {
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 2px 0 4px 12px;
}

.nav-child {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 10px 6px 14px;
  font-size: 12.5px;
  color: var(--muted);
  text-decoration: none;
  border-radius: var(--radius-sm);
  transition: background-color 0.14s ease, color 0.14s ease;
}

.nav-child__dot {
  width: 5px;
  height: 5px;
  border-radius: 999px;
  background: var(--line-strong);
  flex: 0 0 5px;
  transition: background-color 0.14s ease, transform 0.14s ease;
}

.nav-child:hover {
  background: var(--surface-alt);
  color: var(--ink);
}

.nav-child.is-active {
  color: var(--accent);
  font-weight: 600;
  background: var(--accent-soft);
}

.nav-child.is-active .nav-child__dot {
  background: var(--accent);
  transform: scale(1.2);
}

.rail__foot {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  border-top: 1px solid var(--line);
  background: var(--surface-alt);
}

.rail__user {
  display: flex;
  align-items: center;
  gap: 9px;
}

.rail__avatar {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border-radius: 999px;
  background: var(--accent-soft);
  border: 1px solid var(--accent-border);
  color: var(--accent);
  font-size: 12px;
  font-weight: 700;
  flex: 0 0 30px;
}

.rail__user-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.rail__username {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.rail__link {
  font-size: 11.5px;
  color: var(--accent);
  text-decoration: none;
}

.rail__link:hover {
  text-decoration: underline;
}

.rail__add-lab {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 100%;
  height: 36px;
  padding: 0 12px;
  border: 1px solid var(--accent);
  border-radius: var(--radius-sm);
  background: var(--accent);
  color: #ffffff;
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  font-family: inherit;
  transition: background-color 0.14s ease, border-color 0.14s ease;
}

.rail__add-lab:hover {
  background: var(--accent-hover);
  border-color: var(--accent-hover);
}
</style>
