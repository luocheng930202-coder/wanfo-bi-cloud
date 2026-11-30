<template>
 <details><summary>指派独立审核人</summary>
  <p>审核人须已有AI使用、独立审核及两侧数据集的查看、查询、编辑权限，并使用自己的授权范围复查。指派只提供必要技术声明，不提供你的私有说明或历史计数。</p>
  <el-button :disabled="busy" @click="load">刷新独立审核状态</el-button>
  <p v-if="status">{{ label(status.status) }}<span v-if="status.reviewerId"> · 审核人 {{status.reviewerId}}</span>。{{status.notice}}</p>
  <el-form :disabled="busy" label-position="top">
   <el-form-item label="搜索审核人"><el-input v-model="query" maxlength="100"/></el-form-item><el-button :disabled="busy||!query.trim()" @click="search">搜索审核人</el-button>
   <el-form-item label="选择审核人"><el-select v-model="reviewer"><el-option v-for="person in candidates" :key="person.id" :value="person.id" :label="person.name+'（'+person.id+'）'"/></el-select></el-form-item>
   <el-checkbox v-model="confirmed">确认指派此审核人，仅提供必要技术声明，不增加数据权限</el-checkbox>
   <el-button :disabled="busy||!confirmed||!reviewer" @click="assign">确认指派</el-button>
  </el-form><p v-if="error" role="alert">{{error}}</p>
 </details>
</template>
<script setup lang="ts">
import {ref,watch,onBeforeUnmount} from 'vue'
import {relationshipReviewCandidates,assignRelationshipReview,relationshipReviewOwnerStatus} from '@/api/bi/aiRun'
import {unwrapBiData} from '@/api/bi/response'
const props=defineProps<{contractId:string;reviewId:string;version:number}>()
const busy=ref(false),error=ref(''),query=ref(''),candidates=ref<{id:number;name:string}[]>([]),reviewer=ref<number>(),confirmed=ref(false),status=ref<{status:string;reviewerId?:number;notice:string}>()
let alive=true,epoch=0
onBeforeUnmount(()=>{alive=false;epoch++})
watch(()=>[props.contractId,props.reviewId,props.version],()=>{epoch++;status.value=undefined;candidates.value=[];reviewer.value=undefined;confirmed.value=false})
watch(reviewer,()=>{confirmed.value=false})
function label(value:string){return ({NOT_ASSIGNED:'尚未指派',ASSIGNED:'已指派，待独立复核',APPROVE_DECLARATION:'历史声明复核通过（未认证）',REQUEST_CHANGES:'退回修改',REJECT:'已拒绝'} as Record<string,string>)[value]||value}
async function run(action:()=>Promise<void>){if(busy.value)return;busy.value=true;error.value='';const turn=epoch;try{await action()}catch{if(alive&&turn===epoch){status.value=undefined;error.value='操作未确认完成，请刷新状态并核对提交有效期、版本及权限；不能自审或覆盖原指派。'}}finally{if(alive&&turn===epoch){busy.value=false;confirmed.value=false}}}
async function load(){const turn=epoch;status.value=undefined;await run(async()=>{const value=unwrapBiData(await relationshipReviewOwnerStatus(props.contractId,props.reviewId,props.version)) as unknown as NonNullable<typeof status.value>;if(alive&&turn===epoch)status.value=value})}
async function search(){const turn=epoch;candidates.value=[];reviewer.value=undefined;await run(async()=>{const value=unwrapBiData(await relationshipReviewCandidates(query.value)) as unknown as typeof candidates.value;if(alive&&turn===epoch)candidates.value=value})}
async function assign(){if(!confirmed.value||!reviewer.value)return;const turn=epoch;await run(async()=>{const value=unwrapBiData(await assignRelationshipReview(props.contractId,props.reviewId,{expectedVersion:props.version,reviewerId:reviewer.value,confirmed:true})) as unknown as NonNullable<typeof status.value>;if(alive&&turn===epoch)status.value=value})}
</script>
