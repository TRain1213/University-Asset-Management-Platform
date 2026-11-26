// 样例数据（S02-3）：全部写死在本文件里，用于演示列表筛选/分页与表单校验。
// 这些不是数据库里的数据，也不来自任何接口；页面上的「样例数据」标记与此对应。
export const sampleRows = [
  { code: 'SAMPLE-001', name: '样例·分光光度计', lab: '样例实验室 A', status: '在用', qty: 2 },
  { code: 'SAMPLE-002', name: '样例·离心机', lab: '样例实验室 A', status: '在用', qty: 1 },
  { code: 'SAMPLE-003', name: '样例·恒温培养箱', lab: '样例实验室 B', status: '闲置', qty: 3 },
  { code: 'SAMPLE-004', name: '样例·电子天平', lab: '样例实验室 B', status: '在用', qty: 4 },
  { code: 'SAMPLE-005', name: '样例·超纯水机', lab: '样例实验室 C', status: '维修中', qty: 1 },
  { code: 'SAMPLE-006', name: '样例·磁力搅拌器', lab: '样例实验室 A', status: '在用', qty: 6 },
  { code: 'SAMPLE-007', name: '样例·真空干燥箱', lab: '样例实验室 C', status: '闲置', qty: 1 },
  { code: 'SAMPLE-008', name: '样例·高效液相色谱仪', lab: '样例实验室 D', status: '在用', qty: 1 },
  { code: 'SAMPLE-009', name: '样例·移液器', lab: '样例实验室 B', status: '在用', qty: 12 },
  { code: 'SAMPLE-010', name: '样例·生物安全柜', lab: '样例实验室 D', status: '维修中', qty: 2 },
  { code: 'SAMPLE-011', name: '样例·冷冻干燥机', lab: '样例实验室 C', status: '闲置', qty: 1 },
  { code: 'SAMPLE-012', name: '样例·紫外分光光度计', lab: '样例实验室 D', status: '在用', qty: 2 },
  { code: 'SAMPLE-013', name: '样例·超声波清洗器', lab: '样例实验室 A', status: '闲置', qty: 3 },
]

export const sampleColumns = [
  { prop: 'code', label: '编号', width: 120 },
  { prop: 'name', label: '名称', minWidth: 140 },
  { prop: 'lab', label: '所属实验室', minWidth: 150 },
  { prop: 'status', label: '状态', width: 100 },
  { prop: 'qty', label: '数量', width: 80, align: 'right' },
]

export const sampleStatusOptions = ['全部', '在用', '闲置', '维修中']

export const sampleFields = [
  { key: 'name', label: '名称', placeholder: '例如：样例·离心机', required: true },
  { key: 'code', label: '编号', placeholder: 'DEV-001（三位数字）', required: true, pattern: '^DEV-[0-9]{3}$', patternMessage: '编号须形如 DEV-001' },
  { key: 'lab', label: '所属实验室', placeholder: '例如：样例实验室 A', required: true },
  { key: 'qty', label: '数量', placeholder: '正整数', required: true, kind: 'number' },
  { key: 'note', label: '备注', placeholder: '选填', required: false },
]