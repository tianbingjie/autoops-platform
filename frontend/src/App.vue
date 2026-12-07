<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from './stores/auth'
const auth=useAuthStore(), route=useRoute(), router=useRouter()
const admin=computed(()=>auth.user?.roles.some(r=>['ADMIN','OPS_MANAGER'].includes(r)))
function logout(){auth.logout();router.push('/login')}
</script>
<template>
  <router-view v-if="route.meta.public" />
  <el-container v-else class="shell">
    <el-aside width="232px" class="sidebar">
      <div class="brand"><span class="brand-mark">AO</span><div><b>AutoOps</b><small>生产运维控制台</small></div></div>
      <el-menu router :default-active="route.path" class="nav">
        <el-menu-item index="/">运行总览</el-menu-item><el-menu-item index="/assets">CMDB 资产</el-menu-item>
        <el-menu-item index="/applications">应用拓扑</el-menu-item><el-menu-item index="/monitoring">监控告警</el-menu-item><el-menu-item index="/quick-commands">快捷命令</el-menu-item><el-menu-item index="/templates">模板管理</el-menu-item><el-menu-item index="/schedules">作业管理</el-menu-item><el-menu-item index="/jobs">执行历史</el-menu-item>
        <el-menu-item index="/work-orders">工单与变更</el-menu-item><el-menu-item index="/access-requests">临时访问</el-menu-item><el-menu-item index="/tokens">API 令牌</el-menu-item><el-menu-item v-if="admin" index="/terminal-sessions">在线会话</el-menu-item><el-menu-item v-if="admin" index="/runners">执行器</el-menu-item><el-menu-item v-if="admin" index="/users">用户与权限</el-menu-item><el-menu-item v-if="admin" index="/audit">审计日志</el-menu-item>
      </el-menu>
      <div class="operator"><span class="status-dot"></span><div><b>{{auth.user?.username}}</b><small>{{auth.user?.roles.join(' / ')}}</small></div><el-button link @click="logout">退出</el-button></div>
    </el-aside>
    <el-main class="main"><router-view /></el-main>
  </el-container>
</template>
