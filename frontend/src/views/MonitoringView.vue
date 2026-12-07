<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, errorMessage } from '../api'
import { useAuthStore } from '../stores/auth'

const auth = useAuthStore()
const canManage = computed(() => auth.user?.roles.some(role => ['ADMIN', 'OPS_MANAGER'].includes(role)))
const tab = ref('alerts')
const alerts = ref<any[]>([])
const rules = ref<any[]>([])
const windows = ref<any[]>([])
const loading = ref(false)
const ruleDialog = ref(false)
const windowDialog = ref(false)
const filter = reactive({ status: '', severity: '' })
const ruleForm = reactive({ name: '', metric: 'MEMORY_USED_PERCENT', operator: 'GREATER_OR_EQUAL', threshold: 90, durationSeconds: 300, severity: 'WARNING', environment: '', businessUnit: '', enabled: true, webhookEnabled: true })
const windowForm = reactive<any>({ name: '', scopeType: 'ASSET', scopeValue: '', range: [], reason: '', ticketNo: '' })
const metrics: any = { AVAILABILITY: '可用性', LATENCY_MS: 'SSH 延迟', LOAD_ONE: '1 分钟负载', MEMORY_USED_PERCENT: '内存使用率', DISK_USED_PERCENT: '磁盘使用率' }
const operators: any = { GREATER_THAN: '>', GREATER_OR_EQUAL: '≥', LESS_THAN: '<', LESS_OR_EQUAL: '≤' }

async function load() {
  loading.value = true
  try {
    const [alertResult, ruleResult, windowResult] = await Promise.all([
      api.get('/alerts', { params: { status: filter.status || undefined, severity: filter.severity || undefined, size: 100, sort: 'lastObservedAt,desc' } }),
      api.get('/alert-rules'), api.get('/maintenance-windows')
    ])
    alerts.value = alertResult.data.content
    rules.value = ruleResult.data
    windows.value = windowResult.data
  } catch (error) { ElMessage.error(errorMessage(error)) }
  finally { loading.value = false }
}

async function action(row: any, type: string) {
  try {
    let payload: any = {}
    if (type === 'silence') {
      const { value } = await ElMessageBox.prompt('静默时长（分钟）', '静默告警', { inputValue: '60', inputPattern: /^[1-9]\d*$/, inputErrorMessage: '请输入正整数' })
      payload = { until: new Date(Date.now() + Number(value) * 60000).toISOString(), comment: '控制台手工静默' }
    } else {
      const { value } = await ElMessageBox.prompt('请输入处置说明', type === 'acknowledge' ? '确认告警' : '手工恢复', { inputValue: '已核实并处理中' })
      payload = { comment: value }
    }
    await api.post(`/alerts/${row.id}/${type}`, payload)
    ElMessage.success('操作成功')
    await load()
  } catch (error: any) { if (error !== 'cancel' && error !== 'close') ElMessage.error(errorMessage(error)) }
}

async function createIncident(row: any) {
  try {
    await ElMessageBox.confirm('将此告警转为故障工单并开始 SLA 跟踪？', '创建故障工单', { type: 'warning' })
    const { data } = await api.post(`/alerts/${row.id}/incident`)
    ElMessage.success(`已创建故障工单 ${data.orderNo}`)
    await load()
  } catch (error: any) { if (error !== 'cancel') ElMessage.error(errorMessage(error)) }
}

async function createRule() {
  try {
    await api.post('/alert-rules', { ...ruleForm, environment: ruleForm.environment || null, businessUnit: ruleForm.businessUnit || null })
    ElMessage.success('规则已创建')
    ruleDialog.value = false
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

async function createWindow() {
  try {
    if (windowForm.range.length !== 2) throw new Error('请选择维护时间')
    await api.post('/maintenance-windows', { name: windowForm.name, scopeType: windowForm.scopeType, scopeValue: windowForm.scopeType === 'ALL' ? null : windowForm.scopeValue, startsAt: new Date(windowForm.range[0]).toISOString(), endsAt: new Date(windowForm.range[1]).toISOString(), reason: windowForm.reason, ticketNo: windowForm.ticketNo || null })
    ElMessage.success('维护窗口已创建')
    windowDialog.value = false
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

async function disableWindow(row: any) {
  try {
    await ElMessageBox.confirm('确认停用此维护窗口？', '停用维护窗口', { type: 'warning' })
    await api.post(`/maintenance-windows/${row.id}/disable`)
    await load()
  } catch (error: any) { if (error !== 'cancel') ElMessage.error(errorMessage(error)) }
}

onMounted(load)
</script>

<template>
  <header class="page-head"><div><h1>监控告警</h1><p>指标阈值、事件处置、静默通知与维护窗口</p></div><el-button @click="load">刷新</el-button></header>
  <section class="panel">
    <el-tabs v-model="tab">
      <el-tab-pane label="告警事件" name="alerts">
        <div class="toolbar">
          <el-select v-model="filter.status" clearable placeholder="全部状态" style="width:160px"><el-option v-for="s in ['PENDING','FIRING','ACKNOWLEDGED','RESOLVED']" :key="s" :value="s" /></el-select>
          <el-select v-model="filter.severity" clearable placeholder="全部级别" style="width:150px"><el-option v-for="s in ['INFO','WARNING','CRITICAL']" :key="s" :value="s" /></el-select>
          <el-button type="primary" @click="load">查询</el-button>
        </div>
        <el-table v-loading="loading" :data="alerts">
          <el-table-column label="级别" width="100"><template #default="s"><el-tag :type="s.row.severity==='CRITICAL'?'danger':s.row.severity==='WARNING'?'warning':'info'">{{s.row.severity}}</el-tag></template></el-table-column>
          <el-table-column label="状态" width="140"><template #default="s"><el-tag :type="s.row.status==='FIRING'?'danger':s.row.status==='ACKNOWLEDGED'?'warning':s.row.status==='RESOLVED'?'success':'info'">{{s.row.status}}</el-tag></template></el-table-column>
          <el-table-column label="资产" min-width="150"><template #default="s"><b>{{s.row.hostname}}</b><small class="cell-note">{{s.row.assetCode}}</small></template></el-table-column>
          <el-table-column prop="ruleName" label="规则" min-width="150" />
          <el-table-column prop="summary" label="摘要" min-width="300" />
          <el-table-column prop="lastObservedAt" label="最近发生" min-width="190" />
          <el-table-column label="操作" width="270" fixed="right">
            <template #default="s">
              <el-button v-if="s.row.workOrderId" link type="primary" @click="$router.push('/work-orders')">故障单 #{{s.row.workOrderId}}</el-button>
              <el-button v-else-if="s.row.status!=='PENDING'" link type="danger" @click="createIncident(s.row)">转故障</el-button>
              <template v-if="s.row.status!=='RESOLVED'">
                <el-button v-if="s.row.status==='FIRING'" link type="primary" @click="action(s.row,'acknowledge')">确认</el-button>
                <el-button link @click="action(s.row,'silence')">静默</el-button>
                <el-button link type="success" @click="action(s.row,'resolve')">恢复</el-button>
              </template>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="告警规则" name="rules">
        <div class="toolbar"><el-button v-if="canManage" type="primary" @click="ruleDialog=true">新建规则</el-button></div>
        <el-table :data="rules">
          <el-table-column prop="name" label="名称" />
          <el-table-column label="条件" min-width="240"><template #default="s">{{metrics[s.row.metric]}} {{operators[s.row.operator]}} {{s.row.threshold}}</template></el-table-column>
          <el-table-column label="持续时间"><template #default="s">{{s.row.durationSeconds}} 秒</template></el-table-column>
          <el-table-column prop="severity" label="级别" />
          <el-table-column label="范围"><template #default="s">{{s.row.environment||'全部环境'}} / {{s.row.businessUnit||'全部业务'}}</template></el-table-column>
          <el-table-column label="状态"><template #default="s"><el-tag :type="s.row.enabled?'success':'info'">{{s.row.enabled?'启用':'停用'}}</el-tag></template></el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="维护窗口" name="maintenance">
        <div class="toolbar"><el-button v-if="canManage" type="primary" @click="windowDialog=true">新建维护窗口</el-button></div>
        <el-table :data="windows">
          <el-table-column prop="name" label="名称" /><el-table-column label="范围"><template #default="s">{{s.row.scopeType}} {{s.row.scopeValue||''}}</template></el-table-column>
          <el-table-column prop="startsAt" label="开始" min-width="190" /><el-table-column prop="endsAt" label="结束" min-width="190" /><el-table-column prop="reason" label="原因" min-width="220" />
          <el-table-column label="状态"><template #default="s"><el-tag :type="s.row.active?'success':s.row.enabled?'warning':'info'">{{s.row.active?'进行中':s.row.enabled?'待生效/已结束':'已停用'}}</el-tag></template></el-table-column>
          <el-table-column v-if="canManage" label="操作" width="100"><template #default="s"><el-button v-if="s.row.enabled" link type="danger" @click="disableWindow(s.row)">停用</el-button></template></el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </section>

  <el-dialog v-model="ruleDialog" title="新建告警规则" width="620px">
    <el-form label-position="top">
      <el-form-item label="名称"><el-input v-model="ruleForm.name" /></el-form-item>
      <div class="form-grid">
        <el-form-item label="指标"><el-select v-model="ruleForm.metric"><el-option v-for="(v,k) in metrics" :key="k" :label="v" :value="k" /></el-select></el-form-item>
        <el-form-item label="比较符"><el-select v-model="ruleForm.operator"><el-option v-for="(v,k) in operators" :key="k" :label="v" :value="k" /></el-select></el-form-item>
        <el-form-item label="阈值"><el-input-number v-model="ruleForm.threshold" :min="0" /></el-form-item>
        <el-form-item label="持续秒数"><el-input-number v-model="ruleForm.durationSeconds" :min="0" /></el-form-item>
        <el-form-item label="级别"><el-select v-model="ruleForm.severity"><el-option v-for="s in ['INFO','WARNING','CRITICAL']" :key="s" :value="s" /></el-select></el-form-item>
        <el-form-item label="环境范围"><el-select v-model="ruleForm.environment" clearable><el-option v-for="s in ['PRODUCTION','STAGING','TEST','DEVELOPMENT']" :key="s" :value="s" /></el-select></el-form-item>
      </div>
      <el-form-item label="业务单元（留空表示全部）"><el-input v-model="ruleForm.businessUnit" /></el-form-item>
      <el-checkbox v-model="ruleForm.enabled">立即启用</el-checkbox><el-checkbox v-model="ruleForm.webhookEnabled">发送 Webhook</el-checkbox>
    </el-form>
    <template #footer><el-button @click="ruleDialog=false">取消</el-button><el-button type="primary" @click="createRule">创建</el-button></template>
  </el-dialog>

  <el-dialog v-model="windowDialog" title="新建维护窗口" width="620px">
    <el-form label-position="top">
      <el-form-item label="名称"><el-input v-model="windowForm.name" /></el-form-item>
      <div class="form-grid"><el-form-item label="范围类型"><el-select v-model="windowForm.scopeType"><el-option label="全部资产" value="ALL" /><el-option label="单个资产（ID/编码）" value="ASSET" /><el-option label="环境" value="ENVIRONMENT" /><el-option label="业务单元" value="BUSINESS_UNIT" /></el-select></el-form-item><el-form-item v-if="windowForm.scopeType!=='ALL'" label="范围值"><el-input v-model="windowForm.scopeValue" /></el-form-item></div>
      <el-form-item label="维护时间"><el-date-picker v-model="windowForm.range" type="datetimerange" start-placeholder="开始" end-placeholder="结束" class="full" /></el-form-item>
      <el-form-item label="维护原因"><el-input v-model="windowForm.reason" type="textarea" /></el-form-item><el-form-item label="工单号"><el-input v-model="windowForm.ticketNo" /></el-form-item>
    </el-form>
    <template #footer><el-button @click="windowDialog=false">取消</el-button><el-button type="primary" @click="createWindow">创建</el-button></template>
  </el-dialog>
</template>
