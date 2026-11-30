<template>
  <div class="semantic-settings">
    <header><div><h1>AI 业务语义</h1><p>选择可信的已发布指标，维护业务别名和认证版本。</p></div><el-button v-if="canManage && !error && !loading" type="primary" @click="edit()">新建业务域</el-button></header>
    <el-alert v-if="!canManage" title="暂无AI业务语义管理权限，请联系管理员授权。" type="warning" :closable="false" />
    <el-alert v-if="canManage" title="发布会核对指标口径版本及完整性。新草稿不会替换当前认证版本；底层指标变更或失权后，相关业务域停止向该用户提供。" type="info" :closable="false" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <el-table v-if="canManage && !error" v-loading="loading" :data="domains" empty-text="尚未创建业务语义域">
      <el-table-column label="业务域"><template #default="{row}"><strong>{{ row.definition.name }}</strong><div class="muted">{{ row.code }}</div></template></el-table-column>
      <el-table-column label="指标数"><template #default="{row}">{{ row.definition.metrics.length }}</template></el-table-column>
      <el-table-column prop="lastRevision" label="最新版本" /><el-table-column label="认证版本"><template #default="{row}">{{ row.publishedRevision || '未发布' }}</template></el-table-column>
      <el-table-column label="最新状态"><template #default="{row}"><el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'">{{ row.status === 'PUBLISHED' ? '已发布' : '草稿' }}</el-tag></template></el-table-column>
      <el-table-column label="操作" width="260"><template #default="{row}"><el-button link type="primary" @click="edit(row)">创建下一版</el-button><el-button v-if="row.status === 'DRAFT'" link type="primary" :disabled="publishing !== undefined" :loading="publishing === row.id" @click="publish(row)">认证发布</el-button><el-button link @click="history(row)">历史</el-button></template></el-table-column>
    </el-table>
    <el-dialog v-model="visible" title="语义版本草稿" width="760px">
      <el-form label-width="100px" :disabled="saving">
        <el-form-item label="业务域编码"><el-input v-model="code" :disabled="domainId !== undefined" placeholder="例如 canteen，创建后不可修改" maxlength="64" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="definition.name" maxlength="100" /></el-form-item>
        <el-form-item label="业务说明"><el-input v-model="definition.description" type="textarea" maxlength="2000" :rows="2" placeholder="仅描述当前业务域，不填写密钥或连接凭据" /></el-form-item>
        <el-form-item label="添加指标"><el-select v-model="selectedMetric" filterable placeholder="选择已发布指标" style="width:100%" @change="addMetric"><el-option v-for="metric in metrics" :key="metric.id" :value="metric.id" :label="`${metric.name}（${metric.code} / v${metric.publishedVersion}）`" /></el-select></el-form-item>
      </el-form>
      <el-table :data="definition.metrics" empty-text="至少添加一个已发布指标，最多20个">
        <el-table-column label="指标"><template #default="{row}">{{ metricName(row.metricId) }}</template></el-table-column>
        <el-table-column prop="publishedVersion" label="口径版本" width="90" />
        <el-table-column label="业务别名（逗号分隔）" min-width="210"><template #default="{row}"><el-input :disabled="saving" v-model="row.aliasText" placeholder="例如采购额，食材采购金额" /></template></el-table-column>
        <el-table-column width="70"><template #default="{row}"><el-button link type="danger" :disabled="saving" @click="definition.metrics = definition.metrics.filter(item => item.metricId !== row.metricId)">移除</el-button></template></el-table-column>
      </el-table>
      <p class="muted">指标本身需有业务定义、统计粒度、单位和时区。版本过期时请移除后重新添加；跨表关系和口径计算仍由原数据集及指标管理。</p>
      <template #footer><el-button :disabled="saving" @click="visible = false">取消</el-button><el-button type="primary" :loading="saving" @click="save">保存新草稿</el-button></template>
    </el-dialog>
    <el-dialog v-model="historyVisible" title="不可变语义版本" width="850px"><el-table :data="revisions"><el-table-column prop="revision" label="版本" width="70" /><el-table-column prop="status" label="状态" /><el-table-column prop="createdBy" label="创建人ID" /><el-table-column prop="createTime" label="创建时间" /><el-table-column label="定义"><template #default="{row}"><details><summary>{{ row.definition.name }}</summary><pre>{{ JSON.stringify(row.definition, null, 2) }}</pre></details></template></el-table-column></el-table></el-dialog>
  </div>
</template>
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { checkPermi } from '@/utils/permission'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listMetrics, type MetricSummary } from '@/api/bi/metric'
import { listAiSemantics, saveAiSemanticDraft, publishAiSemantic, aiSemanticHistory, type AiSemanticDomain, type AiSemanticDefinition, type AiMetricBinding, type AiSemanticHistory } from '@/api/bi/aiSemantic'
import { unwrapBiData } from '@/api/bi/response'
const domains = ref<AiSemanticDomain[]>([]), metrics = ref<MetricSummary[]>([]), revisions = ref<AiSemanticHistory[]>([])
const loading = ref(false), saving = ref(false), visible = ref(false), historyVisible = ref(false), error = ref(''), publishing = ref<number>()
const domainId = ref<number>(), code = ref(''), expectedRevision = ref(0), selectedMetric = ref<number>()
type EditableDefinition = Omit<AiSemanticDefinition, 'metrics'> & { metrics: (AiMetricBinding & {aliasText?: string})[] }
const definition = ref<EditableDefinition>({ name: '', description: '', metrics: [] })
const canManage = computed(() => checkPermi(['bi:ai:manage']))
async function load() {
  if (!canManage.value) return
  loading.value = true; error.value = ''
  try { const results = await Promise.all([listAiSemantics(), listMetrics()]); domains.value = unwrapBiData(results[0]); metrics.value = unwrapBiData(results[1]).filter(metric => metric.publishStatus === 'published') }
  catch { error.value = '语义配置加载失败，请检查管理权限及后端迁移状态。' }
  finally { loading.value = false }
}
function edit(row?: AiSemanticDomain) { domainId.value = row?.id; code.value = row?.code || ''; expectedRevision.value = row?.lastRevision || 0; definition.value = row ? JSON.parse(JSON.stringify(row.definition)) : { name: '', description: '', metrics: [] }; definition.value.metrics = definition.value.metrics.map(item => ({ ...item, aliasText: item.aliases.join('，') })); selectedMetric.value = undefined; visible.value = true }
function metricName(id: number) { const metric = metrics.value.find(item => item.id === id); return metric ? `${metric.name}（${metric.code}）` : `指标 #${id}（请检查可见性和发布状态）` }
function splitAliases(value: string) { return [...new Set(value.split(/[,，]/).map(item => item.trim()).filter(Boolean))] }
function addMetric(id: number) { const metric = metrics.value.find(item => item.id === id); if (!metric) return; if (definition.value.metrics.length >= 20) { ElMessage.warning('最多20个指标'); return } if (!definition.value.metrics.some(item => item.metricId === id)) definition.value.metrics.push({ metricId: id, publishedVersion: metric.publishedVersion, aliases: [], aliasText: '' }); selectedMetric.value = undefined }
async function save() { saving.value = true; try { await saveAiSemanticDraft({ domainId: domainId.value, code: code.value, expectedRevision: expectedRevision.value, definition: { ...definition.value, metrics: definition.value.metrics.map(item => ({ metricId: item.metricId, publishedVersion: item.publishedVersion, aliases: splitAliases(item.aliasText ?? item.aliases.join('，')) })) } }); visible.value = false; ElMessage.success('新语义草稿已保存'); await load() } catch { /* server validates definition */ } finally { saving.value = false } }
async function publish(row: AiSemanticDomain) { try { await ElMessageBox.confirm('将复核指标版本并将此草稿设为当前认证版本，是否继续？', '认证发布'); publishing.value = row.id; await publishAiSemantic(row.id, row.lastRevision); ElMessage.success('已认证发布'); await load() } catch { /* cancelled or request interceptor displays error */ } finally { publishing.value = undefined } }
async function history(row: AiSemanticDomain) { try { revisions.value = unwrapBiData(await aiSemanticHistory(row.id)); historyVisible.value = true } catch { /* request interceptor displays error */ } }
onMounted(load)
</script>
<style scoped>
.semantic-settings{padding:28px;max-width:1450px;margin:auto}header{display:flex;justify-content:space-between;align-items:center;gap:16px;margin-bottom:24px}h1{font-size:26px;margin:0 0 8px}header p,.muted{color:var(--el-text-color-secondary);font-size:13px}.el-alert{margin-bottom:16px}pre{white-space:pre-wrap;overflow-wrap:anywhere;max-height:300px;overflow:auto}
</style>
