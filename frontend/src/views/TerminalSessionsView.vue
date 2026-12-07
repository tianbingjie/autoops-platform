<script setup lang="ts">
import {onBeforeUnmount,onMounted,reactive,ref} from 'vue'
import {api,errorMessage} from '../api'
import type {TerminalSession} from '../types'
import {ElMessage,ElMessageBox} from 'element-plus'
import TerminalRecordingReplay from '../components/TerminalRecordingReplay.vue'

const items=ref<TerminalSession[]>([]),loading=ref(false),total=ref(0)
const query=reactive({status:'',actor:'',page:1,size:20})
let timer:number|undefined
const replayVisible=ref(false),replaySession=ref<TerminalSession|null>(null)
function replay(row:TerminalSession){replaySession.value=row;replayVisible.value=true}
function duration(row:TerminalSession){const end=row.endedAt?new Date(row.endedAt).getTime():Date.now();return Math.max(0,Math.floor((end-new Date(row.startedAt).getTime())/1000))+' 秒'}
function bytes(value:number){if(value<1024)return value+' B';if(value<1048576)return(value/1024).toFixed(1)+' KB';return(value/1048576).toFixed(1)+' MB'}
async function load(){loading.value=true;try{const{data}=await api.get('/terminal-sessions',{params:{status:query.status||undefined,actor:query.actor||undefined,page:query.page-1,size:query.size,sort:'startedAt,desc'}});items.value=data.content;total.value=data.totalElements}catch(e){ElMessage.error(errorMessage(e))}finally{loading.value=false}}
async function disconnect(row:TerminalSession){try{await ElMessageBox.confirm(`确认强制断开 ${row.actor} 到 ${row.hostname} 的 SSH 会话？`,'强制断开',{type:'warning'});await api.post(`/terminal-sessions/${row.id}/disconnect`);ElMessage.success('断开指令已发送');await load()}catch(e:any){if(e!=='cancel')ElMessage.error(errorMessage(e))}}
onMounted(()=>{load();timer=window.setInterval(load,10000)})
onBeforeUnmount(()=>{if(timer)window.clearInterval(timer)})
</script>
<template>
  <header class="page-head"><div><h1>在线会话</h1><p>集中治理 Web SSH 会话，追踪连接来源、时长与传输量</p></div><el-button @click="load">刷新</el-button></header>
  <section class="panel">
    <div class="toolbar"><el-select v-model="query.status" clearable placeholder="全部状态" style="width:160px"><el-option label="在线" value="ONLINE"/><el-option label="连接中" value="CONNECTING"/><el-option label="已结束" value="CLOSED"/><el-option label="失败" value="FAILED"/></el-select><el-input v-model="query.actor" clearable placeholder="操作人" style="width:180px" @keyup.enter="load"/><el-button type="primary" @click="query.page=1;load()">查询</el-button></div>
    <el-table v-loading="loading" :data="items">
      <el-table-column label="状态" width="100"><template #default="s"><el-tag :type="s.row.status==='ONLINE'?'success':s.row.status==='CONNECTING'?'warning':s.row.status==='FAILED'?'danger':'info'">{{s.row.status}}</el-tag></template></el-table-column>
      <el-table-column label="资产" min-width="180"><template #default="s"><b>{{s.row.hostname}}</b><small class="cell-note">{{s.row.assetCode}}</small></template></el-table-column>
      <el-table-column prop="actor" label="操作人" width="120"/><el-table-column prop="sourceIp" label="来源 IP" width="140"/>
      <el-table-column prop="startedAt" label="开始时间" min-width="190"/><el-table-column label="时长" width="100"><template #default="s">{{duration(s.row)}}</template></el-table-column>
      <el-table-column label="流量（入 / 出）" width="150"><template #default="s">{{bytes(s.row.bytesIn)}} / {{bytes(s.row.bytesOut)}}</template></el-table-column>
      <el-table-column prop="endReason" label="结束原因" min-width="150"/>
      <el-table-column label="录像" min-width="170"><template #default="s"><template v-if="s.row.recordingAvailable"><el-button link type="primary" @click="replay(s.row)">回放</el-button><small class="cell-note mono">{{s.row.recordingChecksum?.slice(0,12)}}…</small></template><span v-else>—</span></template></el-table-column>
      <el-table-column label="操作" width="110" fixed="right"><template #default="s"><el-button v-if="['ONLINE','CONNECTING'].includes(s.row.status)" link type="danger" @click="disconnect(s.row)">强制断开</el-button><span v-else>—</span></template></el-table-column>
    </el-table>
    <el-pagination class="mt" v-model:current-page="query.page" v-model:page-size="query.size" :total="total" layout="total, prev, pager, next" @current-change="load"/>
  </section>
  <TerminalRecordingReplay v-if="replaySession" v-model="replayVisible" :session-id="replaySession.id" :title="`${replaySession.actor} → ${replaySession.hostname}`"/>
</template>
