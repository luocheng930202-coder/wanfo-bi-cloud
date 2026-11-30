<template>
 <el-dialog :model-value="visible" title="核心指标验收" width="min(1100px, calc(100vw - 24px))" destroy-on-close @update:model-value="emit('update:visible',$event)" @open="load">
  <el-button :disabled="busy" @click="load">重新加载验收记录</el-button>
  <p v-if="error" role="alert">{{error}}</p>
  <template v-if="data">
   <h3>{{data.metric.name}} · 当前版本 {{data.metric.version}}</h3>
   <el-alert :title="data.notice" type="info" :closable="false" />
   <p v-if="data.metric.kind!=='atomic'" role="alert">当前仅支持原子指标。派生、复合指标尚不能使用此验收机制。</p>
   <template>
    <el-form label-position="top" :disabled="busy" class="policy">
     <el-form-item><el-checkbox v-model="policy.required" :disabled="data.metric.kind!=='atomic'&&!flag(data.policy?.required)">标为核心指标，发布前必须通过全部必需用例</el-checkbox></el-form-item>
     <el-form-item label="通过记录有效期（分钟）"><el-input-number v-model="policy.validMinutes" aria-label="验收有效分钟" :min="5" :max="1440" :precision="0" /></el-form-item>
     <el-form-item label="策略变更原因"><el-input v-model="policy.reason" maxlength="1000" placeholder="至少8个字，关闭阻断也会保留审计记录" /></el-form-item>
     <el-checkbox v-model="policy.confirmed">我已核对策略影响，确认保存发布阻断策略</el-checkbox>
     <el-button :disabled="!policy.confirmed||(data.metric.kind!=='atomic'&&policy.required)" @click="savePolicy">保存验收策略</el-button>
    </el-form>
    <p>判定规则：绝对差值 ≤ max（绝对容差，基准绝对值 × 相对容差）。基准为零时只使用绝对容差。空结果或NULL不视为零。相对容差填写比例，例如0.01表示1%。</p>
    <div class="toolbar"><h3>独立基准与验收用例</h3><el-button :disabled="busy||data.metric.kind!=='atomic'" @click="newCase">新增验收用例</el-button></div>
    <el-table :data="data.cases" border empty-text="尚未登记独立基准；开启核心策略后将阻止发布">
     <el-table-column prop="title" label="用例" min-width="150" />
     <el-table-column prop="period_label" label="期间及适用范围" min-width="180" />
     <el-table-column label="基准类型" min-width="120"><template #default="{row}">{{kindLabels[row.baseline_kind]||row.baseline_kind}}</template></el-table-column>
     <el-table-column prop="expected_value" label="基准值" min-width="100" />
     <el-table-column label="版本与状态" min-width="150"><template #default="{row}">用例v{{row.version}} / 指标v{{row.metric_version}} · {{flag(row.active)?'启用':'停用'}} · {{flag(row.required)?'必需':'参考'}}</template></el-table-column>
     <el-table-column label="操作" width="190"><template #default="{row}"><el-button link :disabled="busy||data.metric.kind!=='atomic'" @click="editCase(row)">编辑基准</el-button><el-button link :disabled="busy||!flag(row.active)||data.metric.kind!=='atomic'" @click="runCase(row)">运行验收</el-button></template></el-table-column>
    </el-table>
    <h3>独立基准版本凭证（最近100条）</h3>
    <p>每次基准变更保留原始范围、文件指纹、负责人和登记账号；旧版本不会被新基准覆盖。</p>
    <el-table :data="data.revisions" border empty-text="尚无基准版本凭证"><el-table-column prop="case_id" label="用例" width="90"/><el-table-column prop="version" label="用例版本" width="100"/><el-table-column prop="actor_id" label="登记账号编号" width="120"/><el-table-column prop="created_at" label="登记时间（UTC）" min-width="180"/><el-table-column label="凭证" width="120"><template #default="{row}"><el-button link @click="showRevision(row)">查看原始基准</el-button></template></el-table-column></el-table>
    <h3>执行与差异记录（最近100条）</h3>
    <p>执行会查询当前授权源数据，不调用模型、不修改业务数据。记录通过后仍需业务负责人核实基准；结果不保证源数据之后没有变化。</p>
    <el-table :data="data.runs" border empty-text="尚无执行记录">
     <el-table-column prop="id" label="编号" width="80" />
     <el-table-column prop="case_id" label="用例" width="80" />
     <el-table-column label="状态" width="100"><template #default="{row}">{{statusLabels[row.status]||row.status}}</template></el-table-column>
     <el-table-column prop="expected_value" label="基准值" min-width="110" />
     <el-table-column label="实际值" min-width="110"><template #default="{row}">{{row.actual_value??'—'}}</template></el-table-column>
     <el-table-column label="差额" min-width="110"><template #default="{row}">{{row.difference_value??'—'}}</template></el-table-column>
     <el-table-column label="允许差额" min-width="110"><template #default="{row}">{{row.permitted_difference??'—'}}</template></el-table-column>
     <el-table-column label="完成时间（UTC）" min-width="190"><template #default="{row}">{{row.finished_at||'执行中'}}</template></el-table-column>
     <el-table-column label="失败说明" min-width="160"><template #default="{row}">{{errorLabels[row.error_code]||row.error_code||'—'}}</template></el-table-column>
    </el-table>
   </template>
  </template>
  <el-dialog v-model="revisionVisible" title="原始基准版本凭证" width="min(760px, calc(100vw - 24px))" append-to-body><template v-if="revision"><el-descriptions :column="1" border><el-descriptions-item label="用例与版本">{{revision.title}} · 用例v{{revision.version}} / 指标v{{revision.metric_version}}</el-descriptions-item><el-descriptions-item label="基准值">{{revision.expected_value}} {{revision.baseline_unit}}</el-descriptions-item><el-descriptions-item label="期间与范围">{{revision.period_label}}</el-descriptions-item><el-descriptions-item label="基准类型">{{kindLabels[revision.baseline_kind]||revision.baseline_kind}}</el-descriptions-item><el-descriptions-item label="来源或报表">{{revision.baseline_reference}}</el-descriptions-item><el-descriptions-item label="文件指纹">{{revision.baseline_sha256}}</el-descriptions-item><el-descriptions-item label="负责人">{{revision.baseline_owner}}</el-descriptions-item><el-descriptions-item label="时区">{{revision.baseline_timezone}}</el-descriptions-item><el-descriptions-item label="变更原因">{{revision.reason}}</el-descriptions-item><el-descriptions-item label="当时计算口径">{{revision.metricDefinition?.measure?.agg||'未登记'}} {{revision.metricDefinition?.measure?.field||''}} · 粒度：{{revision.metricDefinition?.grain||'未登记'}}</el-descriptions-item><el-descriptions-item label="当时指标固定筛选">{{filterText(revision.metricDefinition?.fixedFilters)}}</el-descriptions-item><el-descriptions-item label="用例附加筛选">{{revisionQueryFilters}}</el-descriptions-item></el-descriptions><p>这是当时登记并确认的凭证，不能单凭该记录认定业务报告真实或已获正式签认。</p></template></el-dialog>
  <el-dialog v-model="editing" :title="form.id?'编辑验收基准':'新增验收基准'" width="min(760px, calc(100vw - 24px))" append-to-body :close-on-click-modal="false">
   <p>基准必须来自独立核对的报表、源系统对账或明确标记的合成样本。不能把本次查询结果直接抄作正式业务基准。</p>
   <el-form label-position="top" :disabled="busy">
    <el-form-item label="验收用例名称"><el-input v-model="form.title" maxlength="200" /></el-form-item>
    <el-form-item label="期间及适用范围"><el-input v-model="form.periodLabel" maxlength="200" placeholder="明确期间、粒度、覆盖组织和适用条件" /></el-form-item>
    <el-form-item label="独立基准类型"><el-select v-model="form.baselineKind"><el-option label="已签认报表" value="SIGNED_REPORT"/><el-option label="源系统对账" value="SOURCE_RECONCILIATION"/><el-option v-if="syntheticAllowed" label="合成测试基准（不代表正式业务签认）" value="SYNTHETIC_FIXTURE"/></el-select></el-form-item>
    <label class="file-label">选择基准文件，仅在本机计算文件指纹，不上传正文<input type="file" aria-label="选择基准文件" @change="fingerprint" /></label>
    <el-form-item label="基准来源或报表编号"><el-input v-model="form.baselineReference" maxlength="500" /></el-form-item>
    <el-form-item label="基准文件指纹（SHA256）"><el-input v-model="form.baselineSha256" maxlength="64" placeholder="选择文件自动填入，或填写已核验的文件指纹" /></el-form-item>
    <el-form-item label="业务确认负责人"><el-input v-model="form.baselineOwner" maxlength="200" /></el-form-item>
    <p>基准单位：{{data?.metric.unit||'未定义'}}；时区：{{data?.metric.timeZone||'未定义'}}。须先完善指标口径，验收按当前指标版本保存。</p>
    <QueryFilters v-model="form.filters" :fields="fields" :disabled="busy" />
    <div class="numbers"><el-form-item label="独立基准值"><el-input v-model="form.expected" maxlength="100" /></el-form-item><el-form-item label="绝对容差"><el-input v-model="form.absoluteTolerance" maxlength="100" /></el-form-item><el-form-item label="相对容差（比例）"><el-input v-model="form.relativeTolerance" maxlength="100" /></el-form-item></div>
    <el-checkbox v-model="form.required">发布必需用例</el-checkbox><el-checkbox v-model="form.active">启用此用例</el-checkbox>
    <el-form-item label="基准变更原因"><el-input v-model="form.reason" maxlength="1000" placeholder="至少8个字；改动后旧通过记录不再适用" /></el-form-item>
    <el-checkbox v-model="form.confirmed">我已核对独立基准、适用范围、单位、时区及负责人，确认保存</el-checkbox>
   </el-form>
   <p v-if="editorError" role="alert">{{editorError}}</p>
   <template #footer><el-button :disabled="busy" @click="editing=false">取消</el-button><el-button type="primary" :disabled="busy||!form.confirmed" @click="saveCase">保存独立基准</el-button></template>
  </el-dialog>
 </el-dialog>
</template>
<script setup lang="ts">
import {computed,reactive,ref} from 'vue'
import {ElMessage} from 'element-plus'
import QueryFilters from '@/views/bi/ai/QueryFilters.vue'
import type {AiPlanFilter} from '@/utils/aiQueryPlan'
import {metricFields} from '@/api/bi/metric'
import {unwrapBiData} from '@/api/bi/response'
import {getMetricAcceptance,saveMetricAcceptancePolicy,saveMetricAcceptanceCase,runMetricAcceptance,type AcceptanceOverview,type AcceptanceCase} from '@/api/bi/metricAcceptance'
const props=defineProps<{visible:boolean;metricId:number}>(),emit=defineEmits<{'update:visible':[boolean]}>()
const data=ref<AcceptanceOverview>(),busy=ref(false),error=ref(''),editorError=ref(''),editing=ref(false),fields=ref<{name:string;label?:string}[]>([])
interface HistoricalFilter {field:string;op:string;value?:unknown}
interface HistoricalBaseline extends AcceptanceCase {reason?:string;metricDefinition?:{measure?:{field:string;agg:string};grain?:string;fixedFilters?:HistoricalFilter[]}}
const revisionVisible=ref(false),revision=ref<HistoricalBaseline>()
function filterText(filters?:HistoricalFilter[]){if(!filters?.length)return '无额外筛选';const labels:Record<string,string>={EQ:'等于',NE:'不等于',GT:'大于',GTE:'大于等于',LT:'小于',LTE:'小于等于',LIKE:'文本匹配',IS_NULL:'为空',IS_NOT_NULL:'不为空',IN:'包含于',NOT_IN:'不包含于',BETWEEN:'范围'};return filters.map(filter=>`${filter.field} ${labels[filter.op]||'条件'} ${filter.value==null?'':Array.isArray(filter.value)?filter.value.map(String).join('、'):String(filter.value)}`).join('；')}
const revisionQueryFilters=computed(()=>{try{return filterText(JSON.parse(revision.value?.query_json||'{}').filters)}catch{return '筛选凭证暂不可读'}})
function showRevision(row:AcceptanceOverview['revisions'][number]){try{const value=JSON.parse(row.payload_json);if(!value||typeof value.expected_value!=='string'||typeof value.baseline_reference!=='string')throw new Error('invalid');revision.value=value;revisionVisible.value=true}catch{error.value='版本凭证暂不可读，请核对原记录。'}}
const policy=reactive({required:false,validMinutes:60,reason:'',confirmed:false})
const blank=()=>({id:undefined as number|undefined,expectedVersion:0,title:'',periodLabel:'',baselineKind:'SIGNED_REPORT',baselineReference:'',baselineSha256:'',baselineOwner:'',expected:'',absoluteTolerance:'0',relativeTolerance:'0',filters:[] as AiPlanFilter[],required:true,active:true,reason:'',confirmed:false})
const form=reactive(blank())
const flag=(value:unknown)=>value===true||value===1
const syntheticAllowed=computed(()=>data.value?.metric.code.startsWith('qa_')&&data.value.metric.name.startsWith('验收_'))
const kindLabels:Record<string,string>={SIGNED_REPORT:'已签认报表',SOURCE_RECONCILIATION:'源系统对账',SYNTHETIC_FIXTURE:'合成测试基准'}
const statusLabels:Record<string,string>={RUNNING:'执行中',PASSED:'通过',FAILED:'有差异',ERROR:'未通过'}
const errorLabels:Record<string,string>={INTERRUPTED:'执行中断，需重新验收',ACCESS_OR_VERSION_CHANGED:'权限或定义发生变化',INVALID_RESULT:'返回值不满足单值验收要求',QUERY_FAILED:'查询未完成，请核对数据源'}
async function read(){
 const result=unwrapBiData(await getMetricAcceptance(props.metricId));data.value=result
 Object.assign(policy,{required:flag(result.policy?.required),validMinutes:result.policy?.valid_minutes||60,reason:'',confirmed:false})
 fields.value=result.metric.kind==='atomic'&&result.metric.datasetId>0?(unwrapBiData(await metricFields(result.metric.datasetId))).map(field=>({name:field.name,label:field.showName||field.name})):[]
}
async function load(){if(busy.value)return;busy.value=true;data.value=undefined;fields.value=[];error.value='';try{await read()}catch{data.value=undefined;error.value='验收记录不可用，请核对管理员、指标及数据集权限和后端版本。'}finally{busy.value=false}}
async function savePolicy(){if(!data.value||busy.value)return;busy.value=true;error.value='';try{await saveMetricAcceptancePolicy(props.metricId,{...policy,expectedVersion:data.value.policy?.version||0});await read();ElMessage.success('验收策略已保存')}catch{error.value='策略未确认保存，请重新加载核对；不会自动重试。'}finally{busy.value=false}}
function newCase(){Object.assign(form,blank());editorError.value='';editing.value=true}
function editCase(row:AcceptanceCase){
 try{const query=JSON.parse(row.query_json) as {filters?:{field:string;op:string;value?:unknown}[]};Object.assign(form,blank(),{id:row.id,expectedVersion:row.version,title:row.title,periodLabel:row.period_label,baselineKind:row.baseline_kind,baselineReference:row.baseline_reference,baselineSha256:row.baseline_sha256,baselineOwner:row.baseline_owner,expected:row.expected_value,absoluteTolerance:row.absolute_tolerance,relativeTolerance:row.relative_tolerance,filters:(query.filters||[]).map(f=>({field:f.field,operator:f.op,value:f.value==null?'':String(f.value)})),required:flag(row.required),active:flag(row.active)});editorError.value='';editing.value=true}catch{error.value='用例筛选暂不可读，请核对原记录。'}
}
async function fingerprint(event:Event){
 const file=(event.target as HTMLInputElement).files?.[0];if(!file)return
 if(file.size>20*1024*1024){editorError.value='基准文件最多20MB；仅计算指纹，不上传正文。';return}
 try{const digest=await crypto.subtle.digest('SHA-256',await file.arrayBuffer());form.baselineSha256=Array.from(new Uint8Array(digest),byte=>byte.toString(16).padStart(2,'0')).join('');if(!form.baselineReference)form.baselineReference=file.name;editorError.value=''}catch{editorError.value='文件指纹未计算成功，请重选文件或填写已核验指纹。'}
}
async function saveCase(){
 if(!data.value||busy.value)return;busy.value=true;editorError.value=''
 try{const {filters,...baseline}=form;await saveMetricAcceptanceCase(props.metricId,{...baseline,metricVersion:data.value.metric.version,baselineUnit:data.value.metric.unit,baselineTimeZone:data.value.metric.timeZone,query:{dimensions:[],filters:filters.map(filter=>({field:filter.field,op:filter.operator,value:['IS_NULL','IS_NOT_NULL'].includes(filter.operator)?undefined:filter.value})),limit:1,timeoutSeconds:15}});editing.value=false;await read();ElMessage.success('独立基准已保存，须运行验收后才产生通过记录')}catch{editorError.value='基准未确认保存，请核对必填项、单位、时区、固定筛选和版本；不会自动重试。'}finally{busy.value=false}
}
async function runCase(row:AcceptanceCase){if(busy.value)return;busy.value=true;error.value='';try{const result=unwrapBiData(await runMetricAcceptance(props.metricId,row.id,row.version));await read();ElMessage[result.status==='PASSED'?'success':'warning'](result.status==='PASSED'?'计算对账通过，请核对业务签认依据':'发现差异，已保留记录并阻止核心发布')}catch{error.value='验收未完成或未通过，请刷新执行记录核对；不会自动重新取数。';try{await read()}catch{data.value=undefined}}finally{busy.value=false}}
</script>
<style scoped>
.policy{margin:20px 0;padding:16px;background:var(--el-fill-color-light);border-radius:8px}.toolbar{display:flex;justify-content:space-between;align-items:center;gap:12px}.numbers{display:grid;grid-template-columns:repeat(3,1fr);gap:12px}.file-label{display:grid;gap:8px;margin:16px 0}h3{margin-top:24px}p{line-height:1.7}@media(max-width:650px){.numbers{grid-template-columns:1fr}}
</style>
