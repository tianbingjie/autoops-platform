<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { api, errorMessage } from '../api'

const items = ref<any[]>([])
const loading = ref(false)
const exporting = ref(false)
const query = reactive<any>({ actor: '', action: '', resourceType: '', range: [] })

function params() {
  return {
    actor: query.actor || undefined,
    action: query.action || undefined,
    resourceType: query.resourceType || undefined,
    from: query.range?.[0] instanceof Date ? query.range[0].toISOString() : undefined,
    to: query.range?.[1] instanceof Date ? query.range[1].toISOString() : undefined
  }
}

async function load() {
  loading.value = true
  try {
    items.value = (await api.get('/audit-logs', { params: { ...params(), size: 100, sort: 'createdAt,desc' } })).data.content
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { loading.value = false }
}

async function exportCsv() {
  exporting.value = true
  try {
    const response = await api.get('/audit-logs/export', { params: params(), responseType: 'blob' })
    const disposition = String(response.headers['content-disposition'] || '')
    const filename = disposition.match(/filename=([^;]+)/)?.[1] || 'autoops-audit.csv'
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a'); link.href = url; link.download = filename; link.click()
    URL.revokeObjectURL(url)
    if (response.headers['x-export-truncated'] === 'true') ElMessage.warning('匹配记录超过 10,000 条，本次仅导出前 10,000 条')
    else ElMessage.success('审计证据已导出')
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { exporting.value = false }
}

onMounted(load)
</script>

<template>
  <header class="page-head">
    <div><h1>审计日志</h1><p>关键操作的追加式追踪与合规证据导出</p></div>
    <el-button :loading="exporting" @click="exportCsv">导出 CSV</el-button>
  </header>
  <section class="panel">
    <div class="toolbar">
      <el-input v-model="query.actor" clearable placeholder="操作人" style="width:150px" />
      <el-input v-model="query.action" clearable placeholder="动作" style="width:180px" />
      <el-input v-model="query.resourceType" clearable placeholder="资源类型" style="width:150px" />
      <el-date-picker v-model="query.range" type="datetimerange" start-placeholder="开始时间" end-placeholder="结束时间" range-separator="至" />
      <el-button type="primary" @click="load">查询</el-button>
    </div>
    <el-table :data="items" v-loading="loading">
      <el-table-column prop="createdAt" label="时间" min-width="180" />
      <el-table-column prop="actor" label="操作人" min-width="110" />
      <el-table-column prop="action" label="动作" min-width="170" />
      <el-table-column prop="resourceType" label="资源" min-width="120" />
      <el-table-column prop="resourceId" label="资源 ID" min-width="110" />
      <el-table-column prop="sourceIp" label="来源 IP" min-width="130" />
      <el-table-column prop="result" label="结果" width="90" />
      <el-table-column prop="details" label="摘要" min-width="260" show-overflow-tooltip />
    </el-table>
  </section>
</template>
