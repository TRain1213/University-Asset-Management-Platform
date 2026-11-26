<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ensureSession, session, logout } from '../stores/session'

// 全局左侧导航：所有业务页面共用，路由切换时它不动。
// 分组标题常驻，点开才展开该组页面；当前页面所在的组自动展开；角色不够的页面不出现。
const route = useRoute()

const role = computed(() => (session.user && session.user.role) || '')
const roleLabel = computed(() => ({ SYSTEM_ADMIN: '系统管理员', ASSET_ADMIN: '资产管理员', USER: '使用人员' }[role.value] || ''))

const homePath = computed(() => {
  if (role.value === 'SYSTEM_ADMIN') return '/home/system'
  if (role.value === 'ASSET_ADMIN') return '/home/asset'
  return '/home/user'
})

const allGroups = computed(() => {
  const visible = (item) => !item.roles || item.roles.includes(role.value)
  return [
    {
      key: 'auth',
      label: '认证',
      items: [
        { label: '我的首页', to: homePath.value, test: 'to-home' },
        { label: '个人中心', to: '/profile', test: 'to-profile' },
        { label: '本人历史', to: '/history', test: 'to-history' },
      ],
    },
    {
      key: 'base',
      label: '基础管理',
      items: [
        { label: '人员管理', to: '/users', test: 'to-users', roles: ['SYSTEM_ADMIN'] },
        { label: '实验室管理', to: '/labs', test: 'to-labs', roles: ['SYSTEM_ADMIN'] },
      ],
    },
    {
      key: 'catalog',
      label: '分类管理',
      items: [
        { label: '设备类别', to: '/device-categories', test: 'to-device-categories', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
        { label: '耗材类别', to: '/consumable-categories', test: 'to-consumable-categories', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
        { label: '设备型号', to: '/device-models', test: 'to-device-models', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
      ],
    },
    {
      key: 'device',
      label: '实验设备',
      items: [
        { label: '设备目录', to: '/devices', test: 'to-devices' },
        { label: '申请与审核', to: '/device-applications', test: 'to-device-applications' },
        { label: '借用记录', to: '/device-borrows', test: 'to-device-borrows' },
        { label: '归还记录', to: '/device-returns', test: 'to-device-returns' },
      ],
    },
    {
      key: 'repair',
      label: '维修',
      items: [
        { label: '报修单', to: '/repair-reports', test: 'to-repair-reports' },
        { label: '维修记录', to: '/repair-records', test: 'to-repair-records' },
      ],
    },
    {
      key: 'consumable',
      label: '耗材物资',
      items: [
        { label: '耗材目录', to: '/consumables', test: 'to-consumables' },
        { label: '领用申请', to: '/consumable-applications', test: 'to-consumable-applications' },
        { label: '发放单', to: '/stock-issue-orders', test: 'to-issue-orders' },
        { label: '入库单', to: '/inbound-orders', test: 'to-inbound-orders', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
        { label: '库存流水', to: '/stock-records', test: 'to-stock-records', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
      ],
    },
    {
      key: 'audit',
      label: '审核与追溯',
      items: [{ label: '审核记录', to: '/audit-records', test: 'to-audit-records' }],
    },
    {
      key: 'ledger',
      label: '台账',
      items: [
        { label: '设备台账', to: '/ledgers/devices', test: 'to-ledger-devices', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
        { label: '耗材台账', to: '/ledgers/consumables', test: 'to-ledger-consumables', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
      ],
    },
    {
      key: 'stats',
      label: '统计',
      items: [
        { label: '设备状态分布', to: '/statistics/devices', test: 'to-stats-devices', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
        { label: '耗材库存统计', to: '/statistics/consumable-stock', test: 'to-stats-consumable-stock', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
        { label: '耗材领用统计', to: '/statistics/consumable-issues', test: 'to-stats-consumable-issues', roles: ['ASSET_ADMIN', 'SYSTEM_ADMIN'] },
      ],
    },
  ]
    .map((group) => ({ ...group, items: group.items.filter(visible) }))
    .filter((group) => group.items.length > 0)
})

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

// 会话可能在别的页面才加载完，角色变了要重新判断当前页在哪一组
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

async function onLogout() {
  await logout()
  window.location.assign('/login')
}

onMounted(() => {
  ensureSession().catch(() => {})
})
</script>

<template>
  <aside class="rail">
    <div class="rail__brand">
      <span class="rail__title">实验室资产管控</span>
      <span class="rail__sub" v-text="roleLabel || '未登录'"></span>
    </div>

    <nav class="rail__nav">
      <router-link class="nav-item nav-item--home" :class="{ 'is-active': route.path === '/' }" to="/" data-test="to-overview">
        首页
      </router-link>

      <div v-for="group in allGroups" :key="group.key" class="nav-group">
        <button
          type="button"
          class="nav-item nav-item--group"
          :class="{ 'is-open': isOpen(group.key), 'is-active': group.items.some((i) => isActive(i.to)) }"
          :data-test="'group-' + group.key"
          @click="toggleGroup(group.key)"
        >
          <span v-text="group.label"></span>
          <span class="nav-item__caret" aria-hidden="true" v-text="isOpen(group.key) ? '−' : '+'"></span>
        </button>
        <div v-show="isOpen(group.key)" class="nav-children">
          <router-link
            v-for="item in group.items"
            :key="item.to"
            class="nav-child"
            :class="{ 'is-active': isActive(item.to) }"
            :to="item.to"
            :data-test="item.test"
            v-text="item.label"
          ></router-link>
        </div>
      </div>
    </nav>

    <div class="rail__foot">
      <router-link class="rail__link" to="/profile" data-test="to-profile-foot">个人中心</router-link>
      <button type="button" class="rail__logout" data-test="logout" @click="onLogout">退出登录</button>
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
  background: #ffffff;
}

.rail__brand {
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 2px;
  height: 56px;
  padding: 0 16px;
  border-bottom: 1px solid var(--line);
}

.rail__title {
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.5px;
  color: var(--accent);
}

.rail__sub {
  font-size: 11px;
  color: var(--muted);
}

.rail__nav {
  flex: 1;
  padding: 8px 0;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: none;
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
  padding: 9px 16px;
  border: 0;
  background: transparent;
  font-size: 13px;
  color: var(--accent);
  text-align: left;
  text-decoration: none;
  cursor: pointer;
  font-family: inherit;
}

.nav-item:hover {
  background: #fafbfc;
}

.nav-item.is-active {
  background: var(--tint);
  font-weight: 600;
  border-left: 2px solid var(--accent);
  padding-left: 14px;
}

.nav-item__caret {
  font-size: 14px;
  color: var(--muted);
}

.nav-children {
  display: flex;
  flex-direction: column;
  padding: 2px 0 6px;
}

.nav-child {
  padding: 6px 16px 6px 28px;
  font-size: 12px;
  color: #47505f;
  text-decoration: none;
  border-left: 2px solid transparent;
}

.nav-child:hover {
  background: #fafbfc;
  color: var(--accent);
}

.nav-child.is-active {
  color: var(--accent);
  font-weight: 600;
  border-left-color: var(--accent);
  background: #f7f8fa;
}

.rail__foot {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px 16px;
  font-size: 11px;
  color: var(--muted);
  border-top: 1px solid var(--line);
}

.rail__link {
  color: var(--accent);
  text-decoration: none;
  border-bottom: 1px solid var(--line);
  padding-bottom: 2px;
}

.rail__logout {
  padding: 0;
  border: 0;
  background: transparent;
  font-size: 11px;
  color: var(--muted);
  text-align: left;
  cursor: pointer;
  font-family: inherit;
}
</style>