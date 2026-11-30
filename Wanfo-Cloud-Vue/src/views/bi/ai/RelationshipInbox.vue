<template>
 <details><summary>我的独立关联审核</summary>
  <p>仅显示指派给本人、仍在有效期且本人有权编辑和查询两侧资产的技术声明。复核通过会重新检查当前可见范围；退回或拒绝不取数。审核意见不等于全局认证，不开放自动联表。</p>
  <el-button :disabled="busy" @click="load">加载我的审核任务并复核权限</el-button><p v-if="error" role="alert">{{error}}</p>
  <article v-for="item in records" :key="item.id" :aria-label="'独立审核 '+item.id">
   <h3>关联声明v{{item.version}} · {{label(item.status)}}</h3><p>编号：{{item.id}}；到期：{{item.expiresAt}}</p>
   <template v-if="now<Date.parse(item.expiresAt)">
    <p>数据集{{item.declaration.leftDatasetId}}（{{item.declaration.leftKey}} / 粒度{{item.declaration.leftGrain}}）→ 数据集{{item.declaration.rightDatasetId}}（{{item.declaration.rightKey}} / 粒度{{item.declaration.rightGrain}}）</p>
    <p>{{item.declaration.joinType}} · {{item.declaration.cardinality}}。{{item.notice}}</p>
    <p v-if="item.note">我的历史意见：{{item.note}}；时间：{{item.decidedAt}}</p>
    <el-form v-if="item.status==='ASSIGNED'" :disabled="busy" label-position="top">
     <el-form-item label="复核意见"><el-select v-model="forms[item.id].outcome" @update:model-value="forms[item.id].confirmed=false"><el-option value="APPROVE_DECLARATION" label="声明复核通过（重新检查，未认证）"/><el-option value="REQUEST_CHANGES" label="退回修改"/><el-option value="REJECT" label="拒绝"/></el-select></el-form-item>
     <el-form-item label="复核说明（仅审核人本人可见）"><el-input v-model="forms[item.id].note" @update:model-value="forms[item.id].confirmed=false" type="textarea" maxlength="1000"/></el-form-item>
     <el-checkbox v-model="forms[item.id].confirmed">确认保存不可覆盖的复核意见；复核通过会按本人权限重新检查，不等于认证</el-checkbox>
     <el-button :disabled="busy||!forms[item.id].confirmed||!forms[item.id].note.trim()" @click="decide(item)">保存复核意见</el-button>
    </el-form>
   </template><p v-else>提交已到期，技术声明已隐藏，请重新加载。</p>
  </article>
 </details>
</template>
<script setup lang="ts">
import {ref,onBeforeUnmount} from 'vue'
import {relationshipReviewInbox,decideRelationshipReview} from '@/api/bi/aiRun'
import {unwrapBiData} from '@/api/bi/response'
interface Item {id:string;version:number;status:string;expiresAt:string;notice:string;note?:string;decidedAt?:string;declaration:{leftDatasetId:number;rightDatasetId:number;leftKey:string;rightKey:string;leftGrain:string;rightGrain:string;joinType:string;cardinality:string}}
const records=ref<Item[]>([]),forms=ref<Record<string,{outcome:string;note:string;confirmed:boolean}>>({}),busy=ref(false),error=ref(''),now=ref(Date.now())
let alive=true
const timer=setInterval(()=>{now.value=Date.now()},1000)
onBeforeUnmount(()=>{alive=false;clearInterval(timer)})
function label(value:string){return ({ASSIGNED:'待独立复核',APPROVE_DECLARATION:'历史声明复核通过（未认证）',REQUEST_CHANGES:'退回修改',REJECT:'已拒绝',STALE_DECISION:'历史复核范围已变化'} as Record<string,string>)[value]||value}
async function load(){if(busy.value)return;busy.value=true;records.value=[];forms.value={};error.value='';try{const value=unwrapBiData(await relationshipReviewInbox()) as unknown as Item[];if(alive){forms.value=Object.fromEntries(value.map(item=>[item.id,{outcome:'REQUEST_CHANGES',note:'',confirmed:false}]));records.value=value}}catch{if(alive)error.value='审核任务暂不可读，请核对当前权限、提交版本和有效期。'}finally{if(alive)busy.value=false}}
async function decide(item:Item){const form=forms.value[item.id];if(busy.value||!form?.confirmed)return;busy.value=true;records.value=[];error.value='';try{await decideRelationshipReview(item.id,{outcome:form.outcome,note:form.note,confirmed:true});if(alive)error.value='复核意见已保存，请加载任务复核当前状态。'}catch{if(alive)error.value='尚未确认保存成功，请加载任务核对；意见不能覆盖，不自动重试。'}finally{if(alive){busy.value=false;forms.value={}}}}
</script>
