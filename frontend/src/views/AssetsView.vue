<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, errorMessage } from '../api'
import { useAuthStore } from '../stores/auth'
import SshTerminalDrawer from '../components/SshTerminalDrawer.vue'
import type { Asset, AssetConnection, AssetMonitor, Page } from '../types'

const auth = useAuthStore()
const items = ref<Asset[]>([])
const total = ref(0)
const loading = ref(false)
const assetDialog = ref(false)
const importDialog = ref(false)
const importInput = ref<HTMLInputElement | null>(null)
const importPreview = ref<any | null>(null)
const importing = ref(false)
const connectionDialog = ref(false)
const monitorDrawer = ref(false)
const consoleDrawer = ref(false)
const savingConnection = ref(false)
const testing = ref(false)
const scanning = ref(false)
const selected = ref<Asset | null>(null)
const history = ref<AssetMonitor[]>([])
const query = reactive({ keyword: '', environment: '', status: '', availability: '', page: 1 })
const form = reactive<any>({})
const connection = reactive<any>({
  authType: 'PASSWORD', username: 'autoops', password: '', privateKey: '', privateKeyPassphrase: '',
  hostKeyFingerprint: '', monitoringEnabled: true, version: null
})
const canManageCredential = computed(() => auth.user?.roles.some(role => ['ADMIN', 'OPS_MANAGER'].includes(role)))
const canWriteAssets = computed(() => auth.user?.roles.some(role => ['ADMIN', 'OPS_MANAGER'].includes(role)))
const canTestConnection = computed(() => auth.user?.roles.some(role => ['ADMIN', 'OPS_MANAGER', 'OPERATOR'].includes(role)))
const canUseConsole = computed(() => auth.user?.roles.some(role => ['ADMIN', 'OPS_MANAGER', 'OPERATOR'].includes(role)))

async function load() {
  loading.value = true
  try {
    const { data } = await api.get<Page<Asset>>('/assets', {
      params: { keyword: query.keyword || undefined, environment: query.environment || undefined,
        status: query.status || undefined, availability: query.availability || undefined,
        page: query.page - 1, size: 20, sort: 'hostname,asc' }
    })
    items.value = data.content
    total.value = data.totalElements
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { loading.value = false }
}

function create() {
  Object.assign(form, { assetCode: '', hostname: '', managementIp: '', sshPort: 22, osType: 'Rocky Linux',
    osVersion: '', environment: 'TESTING', criticality: 'GENERAL', status: 'ONLINE', businessUnit: '',
    owner: '', dataCenter: '', zone: '', description: '', tags: [] })
  assetDialog.value = true
}

function openImport() {
  importPreview.value = null
  importDialog.value = true
}

function downloadImportTemplate() {
  const header = 'assetCode,hostname,managementIp,sshPort,osType,osVersion,environment,criticality,status,businessUnit,owner,dataCenter,zone,description,tags'
  const sample = 'SRV-TEST-001,app-01.internal,10.20.1.20,22,Rocky Linux,9.4,TESTING,GENERAL,ONLINE,payment,ops-team,dc-shanghai-1,test-a,application server,linux|app'
  const url = URL.createObjectURL(new Blob([`\uFEFF${header}\r\n${sample}\r\n`], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a'); link.href = url; link.download = 'autoops-assets-template.csv'; link.click()
  URL.revokeObjectURL(url)
}

async function previewImport(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  importing.value = true
  importPreview.value = null
  try {
    const body = new FormData(); body.append('file', file)
    importPreview.value = (await api.post('/assets/imports/preview', body)).data
    if (importPreview.value.invalidRows) ElMessage.warning('预检发现错误，请修正 CSV 后重新上传')
    else ElMessage.success('预检通过，可以确认导入')
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { importing.value = false; input.value = '' }
}

async function commitImport() {
  if (!importPreview.value || importPreview.value.invalidRows) return
  importing.value = true
  try {
    const { data } = await api.post(`/assets/imports/${importPreview.value.batchId}/commit`)
    ElMessage.success(`已成功导入 ${data.createdCount} 台资产`)
    importDialog.value = false
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { importing.value = false }
}

async function saveAsset() {
  try {
    await api.post('/assets', form)
    ElMessage.success('资产已纳管')
    assetDialog.value = false
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

async function changeStatus(row: Asset, target: string) {
  try {
    await api.patch(`/assets/${row.id}/status`, { status: target, version: row.version })
    ElMessage.success('状态已更新')
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

async function openConnection(row: Asset) {
  selected.value = row
  Object.assign(connection, { authType: 'PASSWORD', username: 'autoops', password: '', privateKey: '',
    privateKeyPassphrase: '', hostKeyFingerprint: '', monitoringEnabled: true, version: null })
  if (row.connectionConfigured) {
    try {
      const { data } = await api.get<AssetConnection>(`/assets/${row.id}/connection`)
      Object.assign(connection, data, { password: '', privateKey: '', privateKeyPassphrase: '' })
    } catch (error) { ElMessage.error(errorMessage(error)); return }
  }
  connectionDialog.value = true
}

async function scanHostKey() {
  if (!selected.value) return
  scanning.value = true
  try {
    const { data } = await api.post(`/assets/${selected.value.id}/ssh-host-key/scan`)
    connection.hostKeyFingerprint = data.fingerprint
    ElMessage.warning('已探测指纹；保存前请与目标服务器上的指纹核对')
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { scanning.value = false }
}

async function saveConnection() {
  if (!selected.value) return
  savingConnection.value = true
  try {
    const payload = {
      authType: connection.authType, username: connection.username,
      password: connection.authType === 'PASSWORD' ? connection.password || undefined : undefined,
      privateKey: connection.authType === 'PRIVATE_KEY' ? connection.privateKey || undefined : undefined,
      privateKeyPassphrase: connection.authType === 'PRIVATE_KEY' ? connection.privateKeyPassphrase || undefined : undefined,
      hostKeyFingerprint: connection.hostKeyFingerprint, monitoringEnabled: connection.monitoringEnabled,
      version: connection.version ?? undefined
    }
    const { data } = await api.put<AssetConnection>(`/assets/${selected.value.id}/connection`, payload)
    Object.assign(connection, data, { password: '', privateKey: '', privateKeyPassphrase: '' })
    selected.value.connectionConfigured = true
    selected.value.connectionAuthType = data.authType
    selected.value.monitoringEnabled = data.monitoringEnabled
    ElMessage.success('SSH 连接配置已加密保存')
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { savingConnection.value = false }
}

async function deleteConnection() {
  if (!selected.value) return
  try {
    await ElMessageBox.confirm('删除后自动监控将停止，历史记录仍会保留。确认删除？', '删除 SSH 配置', { type: 'warning' })
    await api.delete(`/assets/${selected.value.id}/connection`)
    ElMessage.success('SSH 连接配置已删除')
    connectionDialog.value = false
    await load()
  } catch (error: any) {
    if (error !== 'cancel') ElMessage.error(errorMessage(error))
  }
}

async function testConnection(row?: Asset | null) {
  const target = row || selected.value
  if (!target) return
  testing.value = true
  try {
    const { data } = await api.post<AssetMonitor>(`/assets/${target.id}/connection/test`)
    target.monitor = data
    const message = data.availabilityStatus === 'HEALTHY' ? 'SSH 连接与状态采集正常' : data.statusMessage
    data.availabilityStatus === 'HEALTHY' ? ElMessage.success(message) : ElMessage.warning(message)
    await loadHistory(target)
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { testing.value = false }
}

async function openMonitor(row: Asset) {
  selected.value = row
  monitorDrawer.value = true
  await loadHistory(row)
}

async function loadHistory(row: Asset) {
  try {
    const { data } = await api.get<AssetMonitor[]>(`/assets/${row.id}/monitor/history`, { params: { size: 50 } })
    history.value = data
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

function openConsole(row: Asset) {
  selected.value = row
  consoleDrawer.value = true
}

function availabilityLabel(status: string) {
  return ({ UNKNOWN: '未检测', HEALTHY: '正常', WARNING: '告警', UNREACHABLE: '不可达' } as any)[status] || status
}
function availabilityType(status: string) {
  return status === 'HEALTHY' ? 'success' : status === 'UNREACHABLE' ? 'danger' : status === 'WARNING' ? 'warning' : 'info'
}
function metric(value?: number, suffix = '') { return value == null ? '--' : `${Number(value).toFixed(value % 1 ? 1 : 0)}${suffix}` }
function uptime(seconds?: number) {
  if (seconds == null) return '--'
  const days = Math.floor(seconds / 86400), hours = Math.floor((seconds % 86400) / 3600)
  return days ? `${days} 天 ${hours} 小时` : `${hours} 小时`
}
function time(value?: string) { return value ? new Date(value).toLocaleString('zh-CN') : '--' }
function trendPoints(key:'memoryUsedPercent'|'diskUsedPercent') {
  const values=[...history.value].reverse().map(row=>row[key]).filter((value):value is number=>value!=null)
  if(values.length<2)return''
  return values.map((value,index)=>`${(index/(values.length-1))*680},${145-(Math.max(0,Math.min(100,value))/100)*130}`).join(' ')
}

onMounted(load)
</script>

<template>
  <header class="page-head">
    <div><h1>CMDB 资产</h1><p>资产纳管、运行状态监控、Web SSH 与自动化任务目标边界</p></div>
    <div v-if="canWriteAssets"><el-button @click="openImport">CSV 导入</el-button><el-button type="primary" @click="create">新增资产</el-button></div>
  </header>

  <section class="panel">
    <div class="toolbar">
      <el-input v-model="query.keyword" clearable placeholder="资产编号 / 主机名 / IP" style="width:260px" @keyup.enter="load" />
      <el-select v-model="query.environment" clearable placeholder="环境" style="width:150px">
        <el-option v-for="x in ['DEVELOPMENT','TESTING','STAGING','PRODUCTION']" :key="x" :label="x" :value="x" />
      </el-select>
      <el-select v-model="query.status" clearable placeholder="生命周期" style="width:140px">
        <el-option v-for="x in ['ONLINE','MAINTENANCE','OFFLINE','RETIRED']" :key="x" :label="x" :value="x" />
      </el-select>
      <el-select v-model="query.availability" clearable placeholder="运行状态" style="width:130px">
        <el-option label="正常" value="HEALTHY" /><el-option label="告警" value="WARNING" /><el-option label="不可达" value="UNREACHABLE" />
      </el-select>
      <el-button @click="load">查询</el-button>
    </div>

    <el-table :data="items" v-loading="loading">
      <el-table-column prop="assetCode" label="资产编号" width="145" />
      <el-table-column prop="hostname" label="主机名" min-width="180" />
      <el-table-column label="管理地址" width="165"><template #default="scope"><span class="mono">{{ scope.row.managementIp }}:{{ scope.row.sshPort }}</span></template></el-table-column>
      <el-table-column prop="environment" label="环境" width="120" />
      <el-table-column label="SSH" width="105"><template #default="scope">
        <el-tag :type="scope.row.connectionConfigured ? 'success' : 'info'" effect="plain">
          {{ scope.row.connectionConfigured ? (scope.row.connectionAuthType === 'PASSWORD' ? '密码' : '密钥') : '未配置' }}
        </el-tag>
      </template></el-table-column>
      <el-table-column label="运行状态" width="125"><template #default="scope">
        <el-tag :type="availabilityType(scope.row.monitor.availabilityStatus)">{{ availabilityLabel(scope.row.monitor.availabilityStatus) }}</el-tag>
        <small v-if="scope.row.monitor.latencyMs != null" class="cell-note">{{ scope.row.monitor.latencyMs }} ms</small>
      </template></el-table-column>
      <el-table-column prop="businessUnit" label="业务" min-width="100" />
      <el-table-column prop="owner" label="负责人" min-width="100" />
      <el-table-column label="生命周期" width="110"><template #default="scope">
        <el-tag :type="scope.row.status === 'ONLINE' ? 'success' : scope.row.status === 'RETIRED' ? 'info' : 'warning'" effect="plain">{{ scope.row.status }}</el-tag>
      </template></el-table-column>
      <el-table-column label="操作" width="335" fixed="right"><template #default="scope">
        <el-button v-if="canManageCredential" link @click="openConnection(scope.row)">连接配置</el-button>
        <el-button v-if="scope.row.connectionConfigured && canTestConnection" link type="primary" :loading="testing" @click="testConnection(scope.row)">检测</el-button>
        <el-button v-if="scope.row.connectionConfigured && canUseConsole" link type="success" @click="openConsole(scope.row)">控制台</el-button>
        <el-button link @click="openMonitor(scope.row)">监控</el-button>
        <el-button v-if="canWriteAssets && scope.row.status === 'ONLINE'" link @click="changeStatus(scope.row,'MAINTENANCE')">维护</el-button>
        <el-button v-if="canWriteAssets && scope.row.status === 'MAINTENANCE'" link @click="changeStatus(scope.row,'ONLINE')">上线</el-button>
        <el-button v-if="canWriteAssets && scope.row.status === 'OFFLINE'" link type="danger" @click="changeStatus(scope.row,'RETIRED')">退役</el-button>
      </template></el-table-column>
    </el-table>
    <el-pagination class="mt" v-model:current-page="query.page" :total="total" :page-size="20" @current-change="load" />
  </section>

  <el-dialog v-model="assetDialog" title="纳管主机资产" width="680px">
    <el-form label-position="top"><el-row :gutter="16">
      <el-col :span="12"><el-form-item label="资产编号"><el-input v-model="form.assetCode" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="主机名"><el-input v-model="form.hostname" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="管理 IP"><el-input v-model="form.managementIp" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="SSH 端口"><el-input-number v-model="form.sshPort" :min="1" :max="65535" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="环境"><el-select v-model="form.environment"><el-option v-for="x in ['DEVELOPMENT','TESTING','STAGING','PRODUCTION']" :key="x" :label="x" :value="x" /></el-select></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="重要等级"><el-select v-model="form.criticality"><el-option v-for="x in ['GENERAL','IMPORTANT','CORE']" :key="x" :label="x" :value="x" /></el-select></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="操作系统"><el-input v-model="form.osType" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="系统版本"><el-input v-model="form.osVersion" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="业务"><el-input v-model="form.businessUnit" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="负责人"><el-input v-model="form.owner" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="数据中心"><el-input v-model="form.dataCenter" /></el-form-item></el-col>
      <el-col :span="12"><el-form-item label="区域"><el-input v-model="form.zone" /></el-form-item></el-col>
    </el-row></el-form>
    <template #footer><el-button @click="assetDialog=false">取消</el-button><el-button type="primary" @click="saveAsset">确认纳管</el-button></template>
  </el-dialog>

  <el-dialog v-model="importDialog" title="CSV 批量导入资产" width="900px">
    <el-alert type="info" :closable="false" show-icon title="先预检、后确认；必须全部行校验通过才会事务性写入，预检结果 30 分钟内有效。标签使用 | 分隔。" />
    <div class="toolbar mt">
      <input ref="importInput" type="file" accept=".csv,text/csv" hidden @change="previewImport" />
      <el-button @click="downloadImportTemplate">下载模板</el-button>
      <el-button type="primary" plain :loading="importing" @click="importInput?.click()">选择 CSV 并预检</el-button>
      <template v-if="importPreview">
        <el-tag type="info">总计 {{ importPreview.totalRows }}</el-tag>
        <el-tag type="success">有效 {{ importPreview.validRows }}</el-tag>
        <el-tag :type="importPreview.invalidRows ? 'danger' : 'success'">错误 {{ importPreview.invalidRows }}</el-tag>
      </template>
    </div>
    <el-table v-if="importPreview" :data="importPreview.rows" max-height="430">
      <el-table-column prop="rowNumber" label="CSV 行" width="80" />
      <el-table-column label="资产编号" width="150"><template #default="s">{{ s.row.values.assetCode }}</template></el-table-column>
      <el-table-column label="主机名" min-width="170"><template #default="s">{{ s.row.values.hostname }}</template></el-table-column>
      <el-table-column label="管理 IP" width="145"><template #default="s">{{ s.row.values.managementIp }}</template></el-table-column>
      <el-table-column label="校验结果" min-width="280"><template #default="s">
        <el-tag v-if="!s.row.errors.length" type="success">通过</el-tag>
        <div v-else class="import-errors"><div v-for="message in s.row.errors" :key="message">{{ message }}</div></div>
      </template></el-table-column>
    </el-table>
    <template #footer><el-button @click="importDialog=false">关闭</el-button><el-button type="primary" :disabled="!importPreview || importPreview.invalidRows > 0" :loading="importing" @click="commitImport">确认导入 {{ importPreview?.validRows || 0 }} 台</el-button></template>
  </el-dialog>

  <el-dialog v-model="connectionDialog" :title="`SSH 连接配置 · ${selected?.hostname || ''}`" width="720px">
    <el-alert type="warning" :closable="false" show-icon title="密码、私钥和私钥口令使用 AES-256-GCM 加密保存，保存后不会再次回显。主机指纹必须在服务器侧核对。" />
    <el-form label-position="top" class="mt">
      <el-row :gutter="16">
        <el-col :span="12"><el-form-item label="认证方式"><el-select v-model="connection.authType" class="full"><el-option label="密码认证" value="PASSWORD" /><el-option label="SSH 私钥" value="PRIVATE_KEY" /></el-select></el-form-item></el-col>
        <el-col :span="12"><el-form-item label="SSH 用户名"><el-input v-model="connection.username" placeholder="建议使用低权限专用账号" /></el-form-item></el-col>
      </el-row>
      <el-form-item v-if="connection.authType === 'PASSWORD'" label="SSH 密码">
        <el-input v-model="connection.password" type="password" show-password :placeholder="connection.version != null ? '留空表示保留原密码' : '请输入 SSH 密码'" />
      </el-form-item>
      <template v-else>
        <el-form-item label="SSH 私钥"><el-input v-model="connection.privateKey" type="textarea" :rows="8" :placeholder="connection.version != null ? '留空表示保留原私钥' : '粘贴 PEM/OpenSSH 私钥'" /></el-form-item>
        <el-form-item label="私钥口令（可选）"><el-input v-model="connection.privateKeyPassphrase" type="password" show-password placeholder="加密私钥的 passphrase；留空表示无口令或保留原口令" /></el-form-item>
      </template>
      <el-form-item label="SSH 主机 SHA256 指纹">
        <div class="inline-field"><el-input v-model="connection.hostKeyFingerprint" class="mono" placeholder="SHA256:..." /><el-button :loading="scanning" @click="scanHostKey">探测指纹</el-button></div>
      </el-form-item>
      <el-form-item label="自动监控"><el-switch v-model="connection.monitoringEnabled" active-text="每分钟采集运行状态" inactive-text="仅手动检测" /></el-form-item>
    </el-form>
    <template #footer>
      <el-button v-if="selected?.connectionConfigured" type="danger" plain @click="deleteConnection">删除配置</el-button>
      <el-button @click="connectionDialog=false">取消</el-button>
      <el-button v-if="selected?.connectionConfigured" :loading="testing" @click="testConnection()">测试连接</el-button>
      <el-button type="primary" :loading="savingConnection" @click="saveConnection">加密保存</el-button>
    </template>
  </el-dialog>

  <el-drawer v-model="monitorDrawer" :title="`运行监控 · ${selected?.hostname || ''}`" size="760px">
    <div v-if="selected" class="monitor-overview">
      <div class="monitor-title"><el-tag size="large" :type="availabilityType(selected.monitor.availabilityStatus)">{{ availabilityLabel(selected.monitor.availabilityStatus) }}</el-tag><span>{{ selected.monitor.statusMessage }}</span><el-button v-if="selected.connectionConfigured && canTestConnection" type="primary" :loading="testing" @click="testConnection(selected)">立即检测</el-button></div>
      <div class="monitor-grid">
        <div><span>SSH 延迟</span><strong>{{ metric(selected.monitor.latencyMs, ' ms') }}</strong></div>
        <div><span>1 分钟负载</span><strong>{{ metric(selected.monitor.loadOne) }}</strong></div>
        <div><span>内存使用率</span><strong>{{ metric(selected.monitor.memoryUsedPercent, '%') }}</strong></div>
        <div><span>根分区使用率</span><strong>{{ metric(selected.monitor.diskUsedPercent, '%') }}</strong></div>
        <div><span>运行时间</span><strong>{{ uptime(selected.monitor.uptimeSeconds) }}</strong></div>
        <div><span>最近检测</span><strong class="small-value">{{ time(selected.monitor.checkedAt) }}</strong></div>
      </div>
      <h3 class="mt">资源趋势（最近 {{history.length}} 次）</h3>
      <div class="trend-chart"><div class="trend-legend"><span class="memory-line">内存</span><span class="disk-line">磁盘</span><small>0% — 100%</small></div><svg viewBox="0 0 680 150" preserveAspectRatio="none" role="img" aria-label="内存与磁盘使用率趋势"><line x1="0" y1="15" x2="680" y2="15" class="threshold-line"/><line x1="0" y1="145" x2="680" y2="145" class="axis-line"/><polyline :points="trendPoints('memoryUsedPercent')" class="memory-series"/><polyline :points="trendPoints('diskUsedPercent')" class="disk-series"/></svg></div>
      <h3 class="mt">最近检查记录</h3>
      <el-table :data="history" max-height="420">
        <el-table-column label="状态" width="100"><template #default="scope"><el-tag :type="availabilityType(scope.row.availabilityStatus)">{{ availabilityLabel(scope.row.availabilityStatus) }}</el-tag></template></el-table-column>
        <el-table-column label="检测时间" width="180"><template #default="scope">{{ time(scope.row.checkedAt) }}</template></el-table-column>
        <el-table-column label="延迟" width="90"><template #default="scope">{{ metric(scope.row.latencyMs, ' ms') }}</template></el-table-column>
        <el-table-column label="内存" width="90"><template #default="scope">{{ metric(scope.row.memoryUsedPercent, '%') }}</template></el-table-column>
        <el-table-column label="磁盘" width="90"><template #default="scope">{{ metric(scope.row.diskUsedPercent, '%') }}</template></el-table-column>
        <el-table-column prop="statusMessage" label="说明" min-width="180" />
      </el-table>
    </div>
  </el-drawer>

  <SshTerminalDrawer v-model="consoleDrawer" :asset="selected" />
</template>
