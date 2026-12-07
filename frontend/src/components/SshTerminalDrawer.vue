<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Terminal } from '@xterm/xterm'
import { FitAddon } from '@xterm/addon-fit'
import '@xterm/xterm/css/xterm.css'
import { api, errorMessage } from '../api'
import type { Asset, SftpUploadResult, SshTerminalTicket } from '../types'

const props = defineProps<{ modelValue:boolean; asset:Asset|null }>()
const emit = defineEmits<{ 'update:modelValue':[value:boolean] }>()

const terminalHost = ref<HTMLElement | null>(null)
const workspace = ref<HTMLElement | null>(null)
const status = ref<'IDLE'|'CONNECTING'|'CONNECTED'|'CLOSED'|'ERROR'>('IDLE')
const statusMessage = ref('尚未连接')
const sessionId = ref('')
const fontSize = ref(14)
const transferPanel = ref(false)
const uploadInput = ref<HTMLInputElement | null>(null)
const uploadFile = ref<File | null>(null)
const uploadDirectory = ref('/tmp')
const downloadPath = ref('/var/log/messages')
const overwrite = ref(false)
const transferring = ref(false)
const transferProgress = ref(0)
type TransferRecord = { direction:'UPLOAD'|'DOWNLOAD'; name:string; path:string; size:number; sha256?:string; at:string }
const transferRecords = ref<TransferRecord[]>([])
let terminal: Terminal | null = null
let fitAddon: FitAddon | null = null
let socket: WebSocket | null = null
let resizeObserver: ResizeObserver | null = null
let pingTimer: number | null = null

const connected = computed(() => status.value === 'CONNECTED')
const statusLabel = computed(() => ({ IDLE:'未连接', CONNECTING:'连接中', CONNECTED:'已连接', CLOSED:'已断开', ERROR:'连接异常' })[status.value])
const statusType = computed(() => status.value === 'CONNECTED' ? 'success' : status.value === 'ERROR' ? 'danger' : status.value === 'CONNECTING' ? 'warning' : 'info')

async function initializeTerminal() {
  await nextTick()
  if (terminal) { fit(); terminal.focus(); return }
  if (!terminalHost.value || !props.asset) return
  terminal = new Terminal({
    cursorBlink: true,
    cursorStyle: 'block',
    fontFamily: '"SFMono-Regular", Menlo, Monaco, Consolas, "Liberation Mono", monospace',
    fontSize: fontSize.value,
    lineHeight: 1.2,
    scrollback: 10_000,
    allowProposedApi: false,
    theme: { background:'#08111f', foreground:'#d9e4f0', cursor:'#5ee7b7', cursorAccent:'#08111f',
      selectionBackground:'#274c61', black:'#08111f', red:'#ff7185', green:'#5ee7b7', yellow:'#f4c95d',
      blue:'#68a9ff', magenta:'#c792ea', cyan:'#56d4dd', white:'#d9e4f0', brightBlack:'#61728a' }
  })
  fitAddon = new FitAddon()
  terminal.loadAddon(fitAddon)
  terminal.open(terminalHost.value)
  terminal.onData(data => send({ type:'input', data }))
  terminal.onResize(size => send({ type:'resize', cols:size.cols, rows:size.rows }))
  resizeObserver = new ResizeObserver(() => fit())
  resizeObserver.observe(terminalHost.value)
  terminal.writeln('\x1b[1;36mAutoOps Web SSH\x1b[0m')
  terminal.writeln(`正在连接 ${props.asset.hostname} (${props.asset.managementIp}:${props.asset.sshPort}) ...\r\n`)
  fit()
  await connect()
}

async function connect() {
  const asset = props.asset
  if (!asset || !terminal) return
  closeSocket(false)
  status.value = 'CONNECTING'
  statusMessage.value = '正在申请一次性连接票据'
  sessionId.value = ''
  try {
    const { data } = await api.post<SshTerminalTicket>(`/assets/${asset.id}/terminal/tickets`)
    const url = new URL(data.webSocketPath, window.location.href)
    url.protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:'
    socket = new WebSocket(url)
    socket.binaryType = 'arraybuffer'
    socket.onopen = () => {
      statusMessage.value = '控制面已连接，正在建立 SSH PTY'
      pingTimer = window.setInterval(() => send({ type:'ping' }), 20_000)
    }
    socket.onmessage = event => handleServerMessage(event)
    socket.onerror = () => {
      status.value = 'ERROR'
      statusMessage.value = 'WebSocket 连接异常'
    }
    socket.onclose = () => {
      stopPing()
      if (status.value !== 'ERROR') status.value = 'CLOSED'
      if (statusMessage.value.includes('正在')) statusMessage.value = '终端连接已关闭'
    }
  } catch (error) {
    status.value = 'ERROR'
    statusMessage.value = errorMessage(error)
    terminal.writeln(`\r\n\x1b[31m${statusMessage.value}\x1b[0m`)
  }
}

function handleServerMessage(event: MessageEvent) {
  if (!terminal) return
  if (event.data instanceof ArrayBuffer) {
    terminal.write(new Uint8Array(event.data))
    return
  }
  try {
    const message = JSON.parse(String(event.data))
    if (message.type === 'connecting') {
      sessionId.value = message.sessionId
      statusMessage.value = '正在连接目标主机'
    } else if (message.type === 'ready') {
      sessionId.value = message.sessionId
      status.value = 'CONNECTED'
      statusMessage.value = `会话已建立 · 空闲 ${Math.floor(message.idleTimeoutSeconds / 60)} 分钟自动断开`
      fit()
      terminal.focus()
    } else if (message.type === 'error') {
      status.value = 'ERROR'
      statusMessage.value = message.message
      terminal.writeln(`\r\n\x1b[31m[AutoOps] ${message.message}\x1b[0m`)
    } else if (message.type === 'warning') {
      statusMessage.value = message.message
      terminal.writeln(`\r\n\x1b[33m[AutoOps] ${message.message}\x1b[0m`)
    } else if (message.type === 'closed') {
      status.value = 'CLOSED'
      statusMessage.value = closeReason(message.reason)
      terminal.writeln(`\r\n\x1b[33m[AutoOps] ${statusMessage.value}\x1b[0m`)
    }
  } catch {
    terminal.writeln('\r\n\x1b[31m[AutoOps] 收到无法解析的控制消息\x1b[0m')
  }
}

function send(payload: Record<string, unknown>) {
  if (socket?.readyState !== WebSocket.OPEN) return
  if (payload.type === 'input' && typeof payload.data === 'string' && payload.data.length > 4000) {
    for (let offset = 0; offset < payload.data.length; offset += 4000) {
      socket.send(JSON.stringify({ type:'input', data:payload.data.slice(offset, offset + 4000) }))
    }
    return
  }
  socket.send(JSON.stringify(payload))
}

function fit() {
  window.setTimeout(() => {
    try { fitAddon?.fit() } catch { /* Drawer animation can briefly report a zero size. */ }
  }, 20)
}

function adjustFont(delta: number) {
  if (!terminal) return
  fontSize.value = Math.max(11, Math.min(20, fontSize.value + delta))
  terminal.options.fontSize = fontSize.value
  fit()
}

function clearScreen() { terminal?.clear() }

function toggleTransferPanel() {
  if (!connected.value) return ElMessage.warning('请先建立 SSH 终端连接')
  transferPanel.value = !transferPanel.value
  fit()
}

function selectUploadFile(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] || null
  if (file && file.size > 50 * 1024 * 1024) {
    ElMessage.error('单个上传文件不能超过 50 MB')
    uploadFile.value = null
  } else uploadFile.value = file
  input.value = ''
}

async function startUpload() {
  const asset = props.asset
  if (!asset || !connected.value || !sessionId.value) return ElMessage.warning('SSH 终端会话未就绪')
  if (!uploadFile.value) return ElMessage.warning('请先选择本地文件')
  if (!uploadDirectory.value.trim().startsWith('/')) return ElMessage.warning('远程目录必须是绝对路径')
  transferring.value = true
  transferProgress.value = 0
  try {
    const body = new FormData()
    body.append('sessionId', sessionId.value)
    body.append('remoteDirectory', uploadDirectory.value.trim())
    body.append('overwrite', String(overwrite.value))
    body.append('file', uploadFile.value)
    const { data } = await api.post<SftpUploadResult>(`/assets/${asset.id}/files/upload`, body, {
      timeout: 0,
      onUploadProgress: event => { if (event.total) transferProgress.value = Math.round(event.loaded * 100 / event.total) }
    })
    transferRecords.value.unshift({ direction:'UPLOAD', name:data.filename, path:data.remotePath,
      size:data.sizeBytes, sha256:data.sha256, at:data.uploadedAt })
    ElMessage.success(`已上传到 ${data.remotePath}`)
    uploadFile.value = null
    transferProgress.value = 100
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { transferring.value = false }
}

async function startDownload() {
  const asset = props.asset
  const remotePath = downloadPath.value.trim()
  if (!asset || !connected.value || !sessionId.value) return ElMessage.warning('SSH 终端会话未就绪')
  if (!remotePath.startsWith('/')) return ElMessage.warning('远程文件路径必须是绝对路径')
  transferring.value = true
  transferProgress.value = 0
  transferRecords.value = []
  try {
    const response = await api.get(`/assets/${asset.id}/files/download`, {
      params: { sessionId:sessionId.value, remotePath }, responseType:'blob', timeout:0,
      onDownloadProgress: event => { if (event.total) transferProgress.value = Math.round(event.loaded * 100 / event.total) }
    })
    const disposition = String(response.headers['content-disposition'] || '')
    const encoded = disposition.match(/filename\*=UTF-8''([^;]+)/i)?.[1]
    const quoted = disposition.match(/filename="([^"]+)"/i)?.[1]
    const filename = encoded ? decodeURIComponent(encoded) : quoted || remotePath.split('/').pop() || 'download.bin'
    const url = URL.createObjectURL(response.data)
    const link = document.createElement('a'); link.href = url; link.download = filename; link.click()
    URL.revokeObjectURL(url)
    transferRecords.value.unshift({ direction:'DOWNLOAD', name:filename, path:remotePath,
      size:response.data.size, at:new Date().toISOString() })
    transferProgress.value = 100
    ElMessage.success(`已下载 ${filename}`)
  } catch (error) { ElMessage.error(errorMessage(error)) } finally { transferring.value = false }
}

function formatBytes(value: number) {
  if (value >= 1024 * 1024) return `${(value / 1024 / 1024).toFixed(1)} MB`
  if (value >= 1024) return `${(value / 1024).toFixed(1)} KB`
  return `${value} B`
}

async function copySelection() {
  const text = terminal?.getSelection()
  if (!text) return ElMessage.info('请先在终端中选择文本')
  try { await navigator.clipboard.writeText(text); ElMessage.success('已复制终端选区') }
  catch { ElMessage.error('浏览器未授予剪贴板权限') }
}

async function pasteClipboard() {
  try {
    const text = await navigator.clipboard.readText()
    if (text) send({ type:'input', data:text })
  } catch { ElMessage.error('浏览器未授予剪贴板权限') }
}

async function toggleFullscreen() {
  if (!workspace.value) return
  if (document.fullscreenElement) await document.exitFullscreen()
  else await workspace.value.requestFullscreen()
  fit()
}

async function reconnect() {
  if (!terminal) return
  terminal.reset()
  terminal.writeln('\x1b[1;36mAutoOps Web SSH\x1b[0m')
  terminal.writeln('正在重新连接...\r\n')
  await connect()
}

async function beforeClose(done: () => void) {
  if (connected.value) {
    try { await ElMessageBox.confirm('关闭窗口将结束当前 SSH 会话，确认继续？', '结束终端会话', { type:'warning' }) }
    catch { return }
  }
  disposeTerminal()
  done()
}

function closeSocket(notify = true) {
  if (notify) send({ type:'close' })
  if (socket && socket.readyState < WebSocket.CLOSING) socket.close(1000, 'client closed')
  socket = null
  stopPing()
}

function stopPing() {
  if (pingTimer != null) window.clearInterval(pingTimer)
  pingTimer = null
}

function disposeTerminal() {
  closeSocket(true)
  resizeObserver?.disconnect()
  resizeObserver = null
  terminal?.dispose()
  terminal = null
  fitAddon = null
  status.value = 'IDLE'
  statusMessage.value = '尚未连接'
  sessionId.value = ''
  transferPanel.value = false
  uploadFile.value = null
  transferProgress.value = 0
}

function closeReason(reason: string) {
  return ({ CLIENT_CLOSED:'会话已主动结束', REMOTE_CLOSED:'远端主机已关闭会话', IDLE_TIMEOUT:'会话因空闲超时结束',
    MAX_DURATION:'会话达到最大时长', BROWSER_DISCONNECTED:'浏览器连接已断开', SSH_CONNECT_FAILED:'SSH 连接失败',
    SSH_STREAM_ERROR:'SSH 数据流已中断', TRANSPORT_ERROR:'网络传输异常' } as Record<string,string>)[reason] || `会话已结束（${reason}）`
}

onBeforeUnmount(disposeTerminal)
</script>

<template>
  <el-drawer :model-value="modelValue" :before-close="beforeClose" size="94%" append-to-body
    class="web-ssh-drawer" @update:model-value="emit('update:modelValue',$event)" @opened="initializeTerminal">
    <template #header>
      <div class="web-ssh-title">
        <span class="terminal-dot"></span>
        <div><strong>{{ asset?.hostname }}</strong><small>{{ asset?.managementIp }}:{{ asset?.sshPort }} · {{ asset?.assetCode }}</small></div>
        <el-tag :type="statusType" effect="dark">{{ statusLabel }}</el-tag>
        <small class="terminal-status-message">{{ statusMessage }}</small>
      </div>
    </template>
    <section ref="workspace" class="web-ssh-workspace">
      <div class="web-ssh-toolbar">
        <div class="terminal-session"><span>SESSION</span><code>{{ sessionId || '等待建立' }}</code></div>
        <div class="toolbar-actions">
          <el-button size="small" @click="copySelection">复制</el-button>
          <el-button size="small" @click="pasteClipboard">粘贴</el-button>
          <el-button size="small" @click="clearScreen">清屏</el-button>
          <el-button size="small" @click="adjustFont(-1)">A−</el-button>
          <el-button size="small" @click="adjustFont(1)">A+</el-button>
          <el-button size="small" @click="toggleFullscreen">全屏</el-button>
          <el-button size="small" :type="transferPanel ? 'success' : 'default'" :disabled="!connected" @click="toggleTransferPanel">文件传输</el-button>
          <el-button size="small" type="primary" plain :disabled="status === 'CONNECTING'" @click="reconnect">重新连接</el-button>
        </div>
      </div>
      <div class="web-ssh-main">
        <div ref="terminalHost" class="xterm-host"></div>
        <aside v-if="transferPanel" class="sftp-panel">
          <div class="sftp-heading"><div><strong>SFTP 文件传输</strong><small>会话关闭后自动禁用</small></div><el-button text @click="toggleTransferPanel">关闭</el-button></div>
          <section class="sftp-section">
            <h4>上传到资产</h4>
            <el-input v-model="uploadDirectory" placeholder="远程目录，如 /tmp" :disabled="transferring" />
            <input ref="uploadInput" type="file" hidden @change="selectUploadFile">
            <button class="sftp-file-picker" :disabled="transferring" @click="uploadInput?.click()">
              <span>{{ uploadFile ? uploadFile.name : '选择本地文件' }}</span>
              <small>{{ uploadFile ? formatBytes(uploadFile.size) : '最大 50 MB' }}</small>
            </button>
            <el-checkbox v-model="overwrite" :disabled="transferring">目标存在时覆盖</el-checkbox>
            <el-button class="full" type="success" :loading="transferring" :disabled="!uploadFile" @click="startUpload">开始上传</el-button>
          </section>
          <section class="sftp-section">
            <h4>从资产下载</h4>
            <el-input v-model="downloadPath" placeholder="远程文件绝对路径" :disabled="transferring" />
            <el-button class="full" type="primary" :loading="transferring" @click="startDownload">下载到本机</el-button>
          </section>
          <el-progress v-if="transferring || transferProgress" :percentage="transferProgress" :stroke-width="7" />
          <section class="sftp-history">
            <h4>本次会话记录</h4>
            <div v-if="!transferRecords.length" class="sftp-empty">暂无传输</div>
            <div v-for="(record,index) in transferRecords" :key="`${record.at}-${index}`" class="sftp-record">
              <el-tag size="small" :type="record.direction === 'UPLOAD' ? 'success' : 'primary'">{{ record.direction === 'UPLOAD' ? '上传' : '下载' }}</el-tag>
              <div><strong>{{ record.name }}</strong><small>{{ record.path }} · {{ formatBytes(record.size) }}</small><code v-if="record.sha256">SHA-256 {{ record.sha256.slice(0,16) }}…</code></div>
            </div>
          </section>
          <footer>仅允许平台配置目录 · 全程校验主机指纹并写入审计</footer>
        </aside>
      </div>
      <footer class="web-ssh-footer">
        <span>输入将直接发送至目标主机 · 支持 Ctrl+C / Ctrl+L / Tab / Vim</span>
        <span>资产凭据不会发送到浏览器 · 会话起止与流量已审计</span>
      </footer>
    </section>
  </el-drawer>
</template>
