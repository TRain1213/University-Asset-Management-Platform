<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ensureSession, session } from '../stores/session'
import { buildNavGroups } from '../utils/navMenu'

// 全局左侧导航：所有业务页面共用，路由切换时它不动。
const route = useRoute()
const router = useRouter()

const role = computed(() => (session.user && session.user.role) || '')
const roleLabel = computed(() =>
  role.value === 'SYSTEM_ADMIN'
    ? '系统管理员'
    : role.value === 'ASSET_ADMIN'
      ? '资产管理员'
      : role.value === 'USER'
        ? '使用人员'
        : '',
)
const homePath = computed(() =>
  role.value === 'SYSTEM_ADMIN' ? '/home/system' : role.value === 'ASSET_ADMIN' ? '/home/asset' : '/home/user',
)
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

const closedKeys = ref([])

function toggleGroup(key) {
  closedKeys.value = closedKeys.value.includes(key)
    ? closedKeys.value.filter((k) => k !== key)
    : [...closedKeys.value, key]
}

function isOpen(key) {
  return !closedKeys.value.includes(key)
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
          <svg class="nav-item__icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
            <path d="M2.5 7 8 2.5 13.5 7v6a.5.5 0 0 1-.5.5H10V10H6v3.5H3a.5.5 0 0 1-.5-.5V7Z" />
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
            <svg class="nav-item__icon" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <template v-if="group.key === 'auth'"><circle cx="8" cy="5.5" r="2.5" /><path d="M3 13.5c.6-2.4 2.6-3.8 5-3.8s4.4 1.4 5 3.8" /></template>
              <template v-else-if="group.key === 'base'"><path d="M2.5 13.5h11M3.5 13.5V5L8 2.5 12.5 5v8.5M6.5 13.5v-3h3v3" /></template>
              <template v-else-if="group.key === 'catalog'"><rect x="2.5" y="2.5" width="4.5" height="4.5" rx="1" /><rect x="9" y="2.5" width="4.5" height="4.5" rx="1" /><rect x="2.5" y="9" width="4.5" height="4.5" rx="1" /><rect x="9" y="9" width="4.5" height="4.5" rx="1" /></template>
              <template v-else-if="group.key === 'device'"><rect x="2" y="3" width="12" height="8" rx="1.2" /><path d="M5.5 13.5h5M8 11v2.5" /></template>
              <template v-else-if="group.key === 'repair'"><path d="M10.2 2.6a3 3 0 0 0-3.6 3.9L2.8 10.3a1.2 1.2 0 0 0 1.7 1.7l3.8-3.8a3 3 0 0 0 3.9-3.6L10.4 6.4 9 5l1.2-2.4Z" /></template>
              <template v-else-if="group.key === 'consumable'"><path d="M2.5 5 8 2.5 13.5 5v6L8 13.5 2.5 11V5Z" /><path d="M2.5 5 8 7.5 13.5 5M8 7.5v6" /></template>
              <template v-else-if="group.key === 'audit'"><rect x="3" y="2.5" width="10" height="11" rx="1.2" /><path d="M5.5 8l1.8 1.8L10.5 6.5" /></template>
              <template v-else-if="group.key === 'ledger'"><path d="M3 2.5h8.5a1 1 0 0 1 1 1v10H4a1 1 0 0 1-1-1v-10Z" /><path d="M5.5 5.5h4.5M5.5 8h4.5M5.5 10.5h2.5" /></template>
              <template v-else-if="group.key === 'stats'"><path d="M2.5 13.5h11M4.5 11V8M8 11V4.5M11.5 11V6.5" /></template>
              <template v-else><circle cx="8" cy="8" r="5.5" /></template>
            </svg>
            <span v-text="group.label"></span>
          </span>
          <svg class="nav-item__caret" :class="{ 'is-rotated': isOpen(group.key) }" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round">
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

    <div v-if="session.user" class="rail__user">
      <div class="rail__avatar">{{ (session.user.name || session.user.username || 'U').slice(0, 1) }}</div>
      <div class="rail__user-meta">
        <b>{{ session.user.name || session.user.username }}</b>
        <small>{{ session.user.username }}</small>
      </div>
    </div>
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
  position: relative;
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

.nav-item--group {
  margin-top: 8px;
  padding: 5px 10px 4px;
  font-size: 11.5px;
  font-weight: 600;
  color: #94a3b8;
  letter-spacing: 0.04em;
  cursor: pointer;
}

.nav-item--group:hover {
  background: var(--surface-alt);
  color: var(--ink-2);
}

.nav-item--group.is-active {
  background: transparent;
  color: var(--ink-2);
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

.nav-item--home.is-active::before {
  content: "";
  position: absolute;
  left: 0;
  top: 7px;
  bottom: 7px;
  width: 3px;
  border-radius: 0 2px 2px 0;
  background: var(--accent);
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
  position: relative;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px 7px 14px;
  font-size: 13px;
  color: var(--ink-2);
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

.nav-child.is-active::before {
  content: "";
  position: absolute;
  left: 0;
  top: 7px;
  bottom: 7px;
  width: 3px;
  border-radius: 0 2px 2px 0;
  background: var(--accent);
}

.nav-child.is-active .nav-child__dot {
  background: var(--accent);
  transform: scale(1.2);
}

.rail__user {
  border-top: 1px solid var(--line);
  padding: 12px 14px;
  display: flex;
  align-items: center;
  gap: 10px;
  flex: 0 0 auto;
  background: var(--surface);
}

.rail__avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--accent-soft);
  border: 1px solid var(--accent-border);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-size: 12px;
  font-weight: 700;
  flex: 0 0 30px;
}

.rail__user-meta {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.rail__user-meta b {
  font-size: 12.5px;
  color: var(--ink);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.rail__user-meta small {
  font-size: 11.5px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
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

/* ---- 质感优化：层级与激活锚点 ---- */
.rail__logo {
  box-shadow: none;
}

.rail__nav {
  padding: 12px 10px;
  gap: 2px;
}

.nav-item {
  position: relative;
  height: 36px;
  padding: 0 10px;
}

.nav-item__left {
  gap: 10px;
}

.nav-item__icon {
  width: 16px;
  height: 16px;
  flex: 0 0 16px;
  color: var(--muted);
  opacity: 1;
}

.nav-item:hover .nav-item__icon {
  color: var(--ink-2);
}

.nav-item--home {
  margin-bottom: 6px;
}

.nav-item--home::after {
  content: "";
  position: absolute;
  left: 10px;
  right: 10px;
  bottom: -4px;
  height: 1px;
  background: var(--line);
}

/* 分组标题：激活时只强调文字与图标，不铺底色，避免与子项抢焦点 */
.nav-item--group.is-active {
  background: transparent;
  color: var(--ink);
  font-weight: 600;
}

.nav-item--group.is-active:hover {
  background: var(--surface-alt);
}

.nav-item.is-active .nav-item__icon {
  color: var(--accent);
}

.nav-item--home.is-active {
  background: var(--accent-soft);
  color: var(--accent);
}

.nav-item--home.is-active::before,
.nav-child.is-active::before {
  content: "";
  position: absolute;
  left: 0;
  top: 8px;
  bottom: 8px;
  width: 3px;
  border-radius: 0 2px 2px 0;
  background: var(--accent);
}

.nav-children {
  position: relative;
  gap: 1px;
  padding: 2px 0 6px 18px;
}

.nav-children::before {
  content: "";
  position: absolute;
  left: 17px;
  top: 2px;
  bottom: 6px;
  width: 1px;
  background: var(--line);
}

.nav-child {
  position: relative;
  height: 32px;
  padding: 0 10px 0 16px;
  font-size: 13px;
  color: var(--ink-2);
}

.nav-child__dot {
  display: none;
}

.nav-child.is-active {
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 600;
}

.nav-child.is-active::before {
  left: -1px;
  top: 7px;
  bottom: 7px;
}
</style>
