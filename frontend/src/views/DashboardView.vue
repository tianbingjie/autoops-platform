<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { api } from '../api'

const metrics = ref({ assets:0,healthyAssets:0,unreachableAssets:0,firingAlerts:0,criticalAlerts:0,onlineSessions:0,runningJobs:0,pendingApprovals:0,openIncidents:0,enabledSchedules:0 })
const capabilities=ref<any>({})

onMounted(async()=>{const[summary,status]=await Promise.all([api.get('/system/summary'),api.get('/system/capabilities')]);metrics.value=summary.data;capabilities.value=status.data})
</script>

<template>
  <header class="page-head"><div><h1>运行总览</h1><p>资产健康、控制面与生产任务实时摘要</p></div><el-tag type="success" effect="plain">控制面在线</el-tag></header>
  <div class="metric-grid">
    <div class="metric"><span>纳管资产</span><strong>{{ metrics.assets }}</strong><em>CMDB 主机</em></div>
    <div class="metric"><span>运行正常</span><strong>{{ metrics.healthyAssets }}</strong><em>SSH 与资源采集正常</em></div>
    <div class="metric"><span>活动告警</span><strong>{{ metrics.firingAlerts }}</strong><em :class="{danger:metrics.criticalAlerts>0}">严重告警 {{metrics.criticalAlerts}}</em></div>
    <div class="metric"><span>连接不可达</span><strong>{{ metrics.unreachableAssets }}</strong><em :class="{danger:metrics.unreachableAssets>0}">需要检查网络或凭据</em></div>
    <div class="metric"><span>在线终端</span><strong>{{metrics.onlineSessions}}</strong><em>受控 Web SSH 会话</em></div>
    <div class="metric"><span>执行中任务</span><strong>{{ metrics.runningJobs }}</strong><em>启用计划 {{metrics.enabledSchedules}}</em></div>
    <div class="metric"><span>待审批</span><strong>{{ metrics.pendingApprovals }}</strong><em :class="{danger:metrics.pendingApprovals>0}">作业 / 访问 / 变更</em></div>
    <div class="metric"><span>未结故障</span><strong>{{metrics.openIncidents}}</strong><em :class="{danger:metrics.openIncidents>0}">受 SLA 跟踪</em></div>
  </div>
  <section class="panel mt"><h3>生产操作原则</h3><el-steps :active="4" align-center><el-step title="资产授权"/><el-step title="模板锁定"/><el-step title="风险审批"/><el-step title="隔离执行"/><el-step title="审计归档"/></el-steps></section>
  <section class="panel mt"><h3>平台能力状态</h3><el-descriptions :column="3" border><el-descriptions-item label="会话录像">{{capabilities.sessionRecording?.status}} / {{capabilities.sessionRecording?.backend}}</el-descriptions-item><el-descriptions-item label="高危命令">{{capabilities.highRiskCommandPolicy?.mode}}</el-descriptions-item><el-descriptions-item label="告警 Webhook">{{capabilities.notificationWebhook?.status}}</el-descriptions-item><el-descriptions-item label="外部身份源">{{capabilities.identityProvider?.external}}</el-descriptions-item><el-descriptions-item label="Redis 会话协调">{{capabilities.multiInstanceSessionCoordination?.redis}}</el-descriptions-item><el-descriptions-item label="S3 对象存储">{{capabilities.objectStorage?.s3}}</el-descriptions-item></el-descriptions></section>
</template>
