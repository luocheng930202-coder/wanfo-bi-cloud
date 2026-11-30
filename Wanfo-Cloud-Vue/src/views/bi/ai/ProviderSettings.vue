<template>
  <div class="ai-settings">
    <header><div><h1>AI 模型配置</h1><p>自主配置模型服务，为后续智能分析提供连接基础。</p></div><el-button v-if="canManage && !error && !loading" type="primary" @click="edit()">新增模型配置</el-button></header>
    <el-alert v-if="!canManage" title="暂无AI模型配置管理权限，请联系管理员授权。" type="warning" :closable="false" />
    <el-alert v-if="canManage" title="平台不设置费用额度；模型服务方的余额和限额仍然生效。超时与单次输出上限用于保护服务稳定性。" type="info" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-table v-if="canManage && !error" v-loading="loading" :data="rows" empty-text="尚未配置模型，可先使用模拟协议验证配置流程">
      <el-table-column prop="name" label="名称" /><el-table-column prop="model" label="模型" />
      <el-table-column prop="endpoint" label="服务地址" min-width="240" show-overflow-tooltip />
      <el-table-column label="协议"><template #default="{row}">{{ row.protocol === 'MOCK' ? '模拟' : '兼容 Chat Completions' }}</template></el-table-column>
      <el-table-column label="密钥"><template #default="{row}">{{ row.keyConfigured ? '已配置' : '未配置' }}</template></el-table-column>
      <el-table-column label="状态"><template #default="{row}">{{ row.enabled ? '启用' : '停用' }}</template></el-table-column>
      <el-table-column label="操作" width="180"><template #default="{row}"><el-button link type="primary" @click="edit(row)">编辑</el-button><el-button link :loading="probing === row.id" :disabled="probing !== undefined" @click="probe(row)">测试连接</el-button></template></el-table-column>
    </el-table>
    <el-dialog v-model="visible" title="模型连接配置" width="600px" @closed="apiKey = ''">
      <el-form label-width="110px" :disabled="saving">
        <el-form-item label="名称"><el-input v-model="form.name" maxlength="100" /></el-form-item>
        <el-form-item label="接入协议"><el-select v-model="form.protocol"><el-option value="OPENAI_COMPATIBLE" label="Chat Completions 兼容协议" /><el-option value="MOCK" label="模拟（不调用模型）" /></el-select></el-form-item>
        <el-form-item v-if="form.protocol !== 'MOCK'" label="基础地址"><el-input v-model="form.endpoint" placeholder="https://服务地址/v1" /><small>填写基础地址，系统追加 /chat/completions；支持本地模型。仅填写可信服务地址。</small></el-form-item>
        <el-form-item label="模型名称"><el-input v-model="form.model" maxlength="200" placeholder="填写服务方提供的模型标识" /></el-form-item>
        <el-form-item label="API 密钥"><el-input v-model="apiKey" type="password" autocomplete="new-password" :disabled="clearKey" :placeholder="form.keyConfigured ? '留空保留原密钥' : '本地免密模型可留空'" /></el-form-item>
        <el-form-item v-if="form.keyConfigured" label="清除密钥"><el-switch v-model="clearKey" @change="apiKey = ''" /></el-form-item>
        <el-form-item label="超时（秒）"><el-input-number v-model="form.timeoutSeconds" :min="1" :max="90" /></el-form-item>
        <el-form-item label="单次输出上限"><el-input-number v-model="form.maxOutputTokens" :min="1" :max="32768" /></el-form-item>
        <el-form-item label="启用"><el-switch v-model="form.enabled" /></el-form-item>
      </el-form>
      <template #footer><el-button :disabled="saving" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存</el-button></template>
    </el-dialog>
  </div>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { checkPermi } from '@/utils/permission'
import { ElMessage } from 'element-plus'
import { listAiProviders, saveAiProvider, probeAiProvider, type AiProvider } from '@/api/bi/ai'
import { unwrapBiData } from '@/api/bi/response'
const defaults = (): AiProvider => ({ name: '', protocol: 'OPENAI_COMPATIBLE', endpoint: '', model: '', enabled: false, timeoutSeconds: 30, maxOutputTokens: 2048, version: 0 })
const rows = ref<AiProvider[]>([]), form = ref(defaults()), apiKey = ref(''), clearKey = ref(false)
const loading = ref(false), saving = ref(false), visible = ref(false), error = ref(''), probing = ref<number>()
const canManage = computed(() => checkPermi(['bi:resource:admin']))
async function load() {
  if (!canManage.value) return
  loading.value = true; error.value = ''
  try { rows.value = unwrapBiData(await listAiProviders()) } catch { error.value = '模型配置加载失败，请检查权限或后端迁移状态。' }
  finally { loading.value = false }
}
function edit(row?: AiProvider) { form.value = row ? { ...row, enabled: Boolean(row.enabled) } : defaults(); apiKey.value = ''; clearKey.value = false; visible.value = true }
async function save() {
  saving.value = true
  try { await saveAiProvider(form.value, apiKey.value, clearKey.value); apiKey.value = ''; visible.value = false; ElMessage.success('已保存'); await load() }
  catch { /* request interceptor displays the server validation error */ }
  finally { saving.value = false }
}
async function probe(row: AiProvider) {
  if (!row.id) return
  probing.value = row.id
  try { const result = unwrapBiData(await probeAiProvider(row.id)); ElMessage.success(result.text) }
  catch { /* provider errors are sanitized by the server */ }
  finally { probing.value = undefined }
}
onMounted(load)
</script>
<style scoped>
.ai-settings{padding:28px;max-width:1400px;margin:auto}.ai-settings header{display:flex;align-items:center;justify-content:space-between;gap:16px;margin-bottom:24px}.ai-settings h1{font-size:26px;margin:0 0 8px}.ai-settings p{color:var(--el-text-color-secondary);margin:0}.el-alert{margin-bottom:16px}small{color:var(--el-text-color-secondary);line-height:1.8}
</style>
