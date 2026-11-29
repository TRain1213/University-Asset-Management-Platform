<script setup>
// 路由层 404：只说明路径不存在并给回首页的口子，不带任何业务逻辑。
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="notfound">
    <div class="notfound__card">
      <p class="notfound__code">404</p>
      <p class="notfound__text">这个地址没有对应页面。</p>
      <button type="button" class="primary" @click="router.push('/')">回到首页</button>
    </div>
  </div>
</template>

<style scoped>
.notfound {
  min-height: 100vh;
  display: grid;
  place-items: center;
  padding: 24px;
  background: var(--canvas);
}
.notfound__card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 36px 48px;
  background: var(--surface);
  border: 1px solid var(--line);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-sm);
}
.notfound__code {
  margin: 0;
  font-size: 48px;
  font-weight: 700;
  letter-spacing: 2px;
  color: var(--accent);
  line-height: 1;
}
.notfound__text {
  margin: 0 0 4px;
  font-size: 14px;
  color: var(--muted);
}
</style>