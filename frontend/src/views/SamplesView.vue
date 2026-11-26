<script setup>
import SampleListTable from '../components/SampleListTable.vue'
import SampleRecordForm from '../components/SampleRecordForm.vue'
</script>

<template>
  <div class="frame">
    <header class="topbar">
      <div class="topbar__left">
        <router-link class="back" to="/" data-test="back-home">返回概览</router-link>
        <span class="topbar__title">列表与表单样板</span>
      </div>
      <span class="topbar__meta">C · 极简分栏 · S02-3</span>
    </header>

    <main class="content">
      <p class="notice" data-test="notice">
        本页是可复用样板：列表用写死在本地的样例数据（13 条），表单提交是本地模拟，两者都不连接后端、不写数据库。
        真实接口目前只有 API-095 健康检查，放在概览页的只读探针里；样板页不调用任何接口。
      </p>

      <div class="stack">
        <SampleListTable title="列表样板（筛选 · 分页 · 重置）" />
        <SampleRecordForm title="表单样板（必填校验 · 失败保留内容）" />
      </div>
    </main>
  </div>
</template>

<style scoped>
.frame {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  background: #ffffff;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 56px;
  flex: 0 0 56px;
  padding: 0 20px;
  border-bottom: 1px solid var(--line);
}

.topbar__left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.back {
  font-size: 12px;
  color: var(--muted);
  text-decoration: none;
}

.back:hover {
  color: var(--accent);
}

.topbar__title {
  font-size: 14px;
  font-weight: 600;
  color: var(--accent);
}

.topbar__meta {
  font-size: 12px;
  color: var(--muted);
}

.content {
  flex: 1;
  padding: 16px 20px 28px;
  overflow-y: auto;
}

.notice {
  margin: 0 0 14px;
  padding: 8px 12px;
  font-size: 12px;
  line-height: 1.7;
  color: var(--muted);
  background: var(--tint);
  border: 1px solid var(--line);
  border-radius: var(--radius);
}

.stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
</style>