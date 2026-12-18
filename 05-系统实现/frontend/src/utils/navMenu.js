// 侧边栏菜单配置：按角色过滤可见菜单项并隐藏空分组
export function buildNavGroups(role, homePath) {
  const visible = (item) => !item.roles || item.roles.includes(role)
  return [
    {
      key: 'auth',
      label: '个人工作区',
      icon: 'M12 12a4 4 0 1 0-4-4 4 4 0 0 0 4 4Zm0 2c-4.4 0-8 2-8 4.5V20h16v-1.5c0-2.5-3.6-4.5-8-4.5Z',
      items: [
        { label: '个人中心', to: '/profile', test: 'to-profile' },
        { label: '本人历史', to: '/history', test: 'to-history' },
      ],
    },
    {
      key: 'base',
      label: '基础管理',
      icon: 'M4 5h16v4H4V5Zm0 6h7v8H4v-8Zm9 0h7v8h-7v-8Z',
      items: [
        { label: '人员管理', to: '/users', test: 'to-users', roles: ['SYSTEM_ADMIN'] },
        { label: '实验室管理', to: '/labs', test: 'to-labs', roles: ['SYSTEM_ADMIN'] },
      ],
    },
    {
      key: 'catalog',
      label: '分类与型号',
      icon: 'M4 6h7v5H4V6Zm9 0h7v5h-7V6ZM4 13h7v5H4v-5Zm9 0h7v5h-7v-5Z',
      items: [
        { label: '设备类别', to: '/device-categories', test: 'to-device-categories', roles: ['ASSET_ADMIN'] },
        { label: '耗材类别', to: '/consumable-categories', test: 'to-consumable-categories', roles: ['ASSET_ADMIN'] },
        { label: '设备型号', to: '/device-models', test: 'to-device-models', roles: ['ASSET_ADMIN'] },
      ],
    },
    {
      key: 'device',
      label: '实验设备',
      icon: 'M5 4h14a1 1 0 0 1 1 1v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1Zm3 14h8v2H8v-2Z',
      items: [
        { label: '设备目录', to: '/devices', test: 'to-devices', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '申请与审核', to: '/device-applications', test: 'to-device-applications', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '借用记录', to: '/device-borrows', test: 'to-device-borrows', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '归还记录', to: '/device-returns', test: 'to-device-returns', roles: ['USER', 'ASSET_ADMIN'] },
      ],
    },
    {
      key: 'repair',
      label: '维修维保',
      icon: 'M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.7-3.7a6 6 0 0 1-7.9 7.9l-6.9 6.9a2.1 2.1 0 1 1-3-3l6.9-6.9a6 6 0 0 1 7.9-7.9l-3.7 3.7Z',
      items: [
        { label: '报修单', to: '/repair-reports', test: 'to-repair-reports', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '维修记录', to: '/repair-records', test: 'to-repair-records', roles: ['USER', 'ASSET_ADMIN'] },
      ],
    },
    {
      key: 'consumable',
      label: '耗材物资',
      icon: 'M12 3 4 7.5v9L12 21l8-4.5v-9L12 3Zm0 2.3 5.5 3.1L12 11.5 6.5 8.4 12 5.3Z',
      items: [
        { label: '耗材目录', to: '/consumables', test: 'to-consumables', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '领用申请', to: '/consumable-applications', test: 'to-consumable-applications', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '发放单', to: '/stock-issue-orders', test: 'to-issue-orders', roles: ['USER', 'ASSET_ADMIN'] },
        { label: '入库单', to: '/inbound-orders', test: 'to-inbound-orders', roles: ['ASSET_ADMIN'] },
        { label: '库存流水', to: '/stock-records', test: 'to-stock-records', roles: ['ASSET_ADMIN'] },
      ],
    },
    {
      key: 'audit',
      label: '审核与追溯',
      icon: 'M9 12l2 2 4-4m6 2a9 9 0 1 1-18 0 9 9 0 0 1 18 0Z',
      items: [{ label: '审核记录', to: '/audit-records', test: 'to-audit-records', roles: ['USER', 'ASSET_ADMIN'] }],
    },
    {
      key: 'ledger',
      label: '资产台账',
      icon: 'M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Zm2 4v2h8V8H8Zm0 4v2h8v-2H8Zm0 4v2h5v-2H8Z',
      items: [
        { label: '设备台账', to: '/ledgers/devices', test: 'to-ledger-devices', roles: ['ASSET_ADMIN'] },
        { label: '耗材台账', to: '/ledgers/consumables', test: 'to-ledger-consumables', roles: ['ASSET_ADMIN'] },
      ],
    },
    {
      key: 'stats',
      label: '数据统计',
      icon: 'M4 19h16v2H4v-2Zm2-3h3v-6H6v6Zm5 0h3V5h-3v11Zm5 0h3v-9h-3v9Z',
      items: [
        { label: '设备状态分布', to: '/statistics/devices', test: 'to-stats-devices', roles: ['ASSET_ADMIN'] },
        { label: '耗材库存统计', to: '/statistics/consumable-stock', test: 'to-stats-consumable-stock', roles: ['ASSET_ADMIN'] },
        { label: '耗材领用统计', to: '/statistics/consumable-issues', test: 'to-stats-consumable-issues', roles: ['ASSET_ADMIN'] },
      ],
    },
  ]
    .map((group) => ({ ...group, items: group.items.filter(visible) }))
    .filter((group) => group.items.length > 0)
}
