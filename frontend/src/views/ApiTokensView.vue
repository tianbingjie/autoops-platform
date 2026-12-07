<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, errorMessage } from '../api'

const tokens = ref<any[]>([])
const permissions = ref<string[]>([])
const dialog = ref(false)
const createdToken = ref('')
const createdDialog = ref(false)
const form = reactive<any>({ name: '', permissions: [], expiresAt: '' })

async function load() {
  try {
    const [tokenResult, permissionResult] = await Promise.all([
      api.get('/api-tokens'), api.get('/api-tokens/available-permissions')
    ])
    tokens.value = tokenResult.data
    permissions.value = permissionResult.data
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

async function createToken() {
  try {
    const payload = {
      name: form.name,
      permissions: form.permissions,
      expiresAt: form.expiresAt ? new Date(form.expiresAt).toISOString() : null
    }
    const { data } = await api.post('/api-tokens', payload)
    createdToken.value = data.token
    dialog.value = false
    createdDialog.value = true
    Object.assign(form, { name: '', permissions: [], expiresAt: '' })
    await load()
  } catch (error) { ElMessage.error(errorMessage(error)) }
}

async function revoke(row: any) {
  try {
    await ElMessageBox.confirm(`确认撤销令牌 ${row.name}？撤销后立即失效。`, '撤销 API 令牌', { type: 'warning' })
    await api.delete(`/api-tokens/${row.id}`)
    ElMessage.success('令牌已撤销')
    await load()
  } catch (error: any) { if (error !== 'cancel') ElMessage.error(errorMessage(error)) }
}

async function copyToken() {
  await navigator.clipboard.writeText(createdToken.value)
  ElMessage.success('已复制到剪贴板')
}

onMounted(load)
</script>

<template>
  <header class="page-head">
    <div><h1>API 令牌</h1><p>为自动化集成签发最小权限、可过期、可撤销的访问凭据</p></div>
    <el-button type="primary" @click="dialog=true">创建令牌</el-button>
  </header>
  <el-alert class="mb" type="warning" :closable="false" title="令牌明文只在创建时显示一次；请存入企业密钥管理系统，不要写入代码仓库。" />
  <section class="panel">
    <el-table :data="tokens">
      <el-table-column prop="name" label="名称" min-width="150" />
      <el-table-column label="前缀" width="150"><template #default="s"><code>{{s.row.tokenPrefix}}…</code></template></el-table-column>
      <el-table-column label="权限" min-width="300"><template #default="s"><el-tag v-for="p in s.row.permissions" :key="p" class="token-permission">{{p}}</el-tag></template></el-table-column>
      <el-table-column prop="expiresAt" label="过期时间" min-width="190"><template #default="s">{{s.row.expiresAt||'永不过期'}}</template></el-table-column>
      <el-table-column prop="lastUsedAt" label="最后使用" min-width="190"><template #default="s">{{s.row.lastUsedAt||'尚未使用'}}</template></el-table-column>
      <el-table-column label="状态" width="100"><template #default="s"><el-tag :type="s.row.active?'success':'info'">{{s.row.active?'有效':'已失效'}}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="100"><template #default="s"><el-button v-if="s.row.active" link type="danger" @click="revoke(s.row)">撤销</el-button></template></el-table-column>
    </el-table>
  </section>

  <el-dialog v-model="dialog" title="创建 API 令牌" width="620px">
    <el-form label-position="top">
      <el-form-item label="名称"><el-input v-model="form.name" maxlength="80" placeholder="例如：发布流水线" /></el-form-item>
      <el-form-item label="权限范围"><el-select v-model="form.permissions" multiple filterable class="full"><el-option v-for="p in permissions" :key="p" :label="p" :value="p" /></el-select></el-form-item>
      <el-form-item label="过期时间（建议设置）"><el-date-picker v-model="form.expiresAt" type="datetime" class="full" /></el-form-item>
    </el-form>
    <template #footer><el-button @click="dialog=false">取消</el-button><el-button type="primary" :disabled="!form.name||!form.permissions.length" @click="createToken">创建</el-button></template>
  </el-dialog>

  <el-dialog v-model="createdDialog" title="保存 API 令牌" width="680px" :close-on-click-modal="false">
    <el-alert type="success" :closable="false" title="令牌已创建。关闭窗口后无法再次查看。" />
    <el-input v-model="createdToken" class="mt mono" type="textarea" :rows="3" readonly />
    <template #footer><el-button type="primary" @click="copyToken">复制令牌</el-button><el-button @click="createdDialog=false;createdToken=''">我已保存</el-button></template>
  </el-dialog>
</template>
