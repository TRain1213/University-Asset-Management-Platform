<script setup>
// 路由层 404：只说明路径不存在并给回首页的口子，不带任何业务逻辑。
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="notfound">
    <p class="notfound__code">404</p>
    <p class="notfound__text">这个地址没有对应页面。</p>
    <el-button size="small" @click="router.push('/')">回到首页</el-button>
  </div>
</template>

<style scoped>
.notfound {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  background: #fbfbfc;
  color: #353841;
}
.notfound__code {
  margin: 0;
  font-size: 40px;
  font-weight: 600;
  letter-spacing: 2px;
  color: #252832;
}
.notfound__text {
  margin: 0;
  font-size: 13px;
  color: #606978;
}
</style>