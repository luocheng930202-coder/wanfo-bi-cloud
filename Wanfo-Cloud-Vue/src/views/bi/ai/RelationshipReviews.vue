<template>
  <section aria-label="关联契约审核提交">
    <h3>我的审核提交 · 草稿v{{ version }}</h3>
    <p>提交会重新检查两侧授权范围，并加密留存当时的计数和声明。私有说明和历史计数仅本人可见；独立审核状态请在指派面板查看，不代表认证；一小时后证据过期。</p>
    <el-button :disabled="busy" @click="load">加载提交记录并复核权限</el-button>
    <el-button :disabled="busy" @click="requestId='';confirmed=false;error=''">开始新的审核提交</el-button>
    <p v-if="error" role="alert">{{ error }}</p>
    <el-form label-position="top" :disabled="busy">
      <el-form-item label="审核说明"><el-input v-model="note" type="textarea" maxlength="1000" /></el-form-item>
      <el-checkbox v-model="confirmed">我确认重新执行两侧检查，并加密留存本次证据供后续审核。</el-checkbox>
      <el-button :disabled="busy||!confirmed||!note.trim()" @click="submit">重新检查并提交审核</el-button>
    </el-form>
    <p v-if="requestId">本次提交编号：{{ requestId }}。保存状态不明时，先加载记录核对；同编号不会重复创建证据。</p>
    <article v-for="item in records" :key="item.id" :aria-label="'审核提交 '+item.id">
      <h4>{{ statusName(status(item)) }} · v{{ item.version }}</h4>
      <p>编号：{{ item.id }}；提交：{{ item.submittedAt }}；到期：{{ item.expiresAt }}</p>
      <p>{{ item.notice }}</p>
      <template v-if="status(item)==='PENDING_REVIEW'">
        <p>{{ item.declaration?.title }}；审核说明：{{ item.note }}</p><RelationshipAssignment :key="item.id" :contract-id="contractId" :review-id="item.id" :version="version"/>
        <table v-if="item.observation">
          <thead><tr><th>数据集</th><th>关联键</th><th>可见行数</th><th>空键行数</th><th>不同非空键数</th><th>重复超额行数</th></tr></thead>
          <tbody><tr v-for="side in [item.observation.left,item.observation.right]" :key="side.datasetId"><td>{{ side.datasetId }}</td><td>{{ side.field }}</td><td>{{ side.visibleRows }}</td><td>{{ side.nullKeyRows }}</td><td>{{ side.distinctNonNullKeys }}</td><td>{{ side.duplicateExcessRows }}</td></tr></tbody>
        </table>
      </template>
      <p v-else>旧计数及声明已隐藏，不作为当前证据使用。</p>
      <template v-if="item.status!=='WITHDRAWN'">
        <el-checkbox v-model="withdrawConfirmed[item.id]" :disabled="busy">确认撤回此提交，保留原证据与撤回记录</el-checkbox>
        <el-button :disabled="busy||!withdrawConfirmed[item.id]" @click="withdraw(item)">撤回审核提交</el-button>
      </template>
    </article>
  </section>
</template>
<script setup lang="ts">
import {ref,watch,onBeforeUnmount} from 'vue'
import RelationshipAssignment from './RelationshipAssignment.vue'
import {listAiRelationshipReviews,submitAiRelationshipReview,withdrawAiRelationshipReview} from '@/api/bi/aiRun'
import {unwrapBiData} from '@/api/bi/response'
interface Side {datasetId:number;field:string;visibleRows:string;nullKeyRows:string;distinctNonNullKeys:string;duplicateExcessRows:string}
interface Review {id:string;version:number;status:string;submittedAt:string;expiresAt:string;notice:string;note?:string;declaration?:{title:string};observation?:{left:Side;right:Side}}
const props=defineProps<{contractId:string;version:number}>()
const note=ref(''),confirmed=ref(false),requestId=ref(''),records=ref<Review[]>([]),busy=ref(false),error=ref(''),withdrawConfirmed=ref<Record<string,boolean>>({}),now=ref(Date.now())
let epoch=0,alive=true
const timer=setInterval(()=>{now.value=Date.now()},1000)
onBeforeUnmount(()=>{alive=false;epoch++;clearInterval(timer)})
watch(()=>[props.contractId,props.version],()=>{epoch++;records.value=[];note.value='';confirmed.value=false;requestId.value='';withdrawConfirmed.value={};error.value=''})
watch(note,()=>{requestId.value='';confirmed.value=false})
function status(item:Review){return item.status==='PENDING_REVIEW'&&now.value>=Date.parse(item.expiresAt)?'EXPIRED':item.status}
function statusName(value:string){return ({PENDING_REVIEW:'证据有效（未认证）',STALE:'草稿或授权范围已变化',EXPIRED:'证据已过期',WITHDRAWN:'已撤回'} as Record<string,string>)[value]||'状态不可用'}
function current(turn:number){return alive&&turn===epoch}
async function load(){const turn=epoch;busy.value=true;records.value=[];withdrawConfirmed.value={};error.value='';confirmed.value=false
 try{const value=unwrapBiData(await listAiRelationshipReviews(props.contractId,props.version)) as unknown as Review[];if(current(turn))records.value=value}
 catch{if(current(turn))error.value='记录暂不可读，请重新加载草稿并核对两侧权限与版本。'}finally{if(current(turn))busy.value=false}}
async function submit(){if(busy.value||!confirmed.value)return;const turn=epoch;busy.value=true;error.value='';records.value=[];withdrawConfirmed.value={};requestId.value||=crypto.randomUUID()
 try{const value=unwrapBiData(await submitAiRelationshipReview(props.contractId,{requestId:requestId.value,expectedVersion:props.version,confirmed:true,note:note.value})) as unknown as Review;if(current(turn))records.value=[value]}
 catch{if(current(turn))error.value='尚未确认提交成功。请先加载记录按提交编号核对，再决定是否重试；不会自动重新取数。'}finally{if(current(turn)){busy.value=false;confirmed.value=false}}}
async function withdraw(item:Review){if(busy.value||!withdrawConfirmed.value[item.id])return;const turn=epoch;busy.value=true;error.value='';records.value=[]
 try{const value=unwrapBiData(await withdrawAiRelationshipReview(props.contractId,item.id,{expectedVersion:props.version,confirmed:true})) as unknown as Review;if(current(turn))records.value=[value]}
 catch{if(current(turn))error.value='撤回状态尚未确认，请加载记录核对；原始证据不会被删除。'}finally{if(current(turn)){busy.value=false;withdrawConfirmed.value={}}}}
</script>
<style scoped>
section{margin:16px 0;padding:16px;border:1px solid var(--el-border-color);border-radius:6px}
article{margin-top:16px;padding-top:12px;border-top:1px solid var(--el-border-color)}
table{width:100%;border-collapse:collapse;font-size:13px}th,td{border:1px solid var(--el-border-color);padding:6px;text-align:left;overflow-wrap:anywhere}
p{overflow-wrap:anywhere}
</style>
