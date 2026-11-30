<template><div class="evidence"><h1>资产引用证据</h1><p>每次打开重新核对访问权限；关系只代表当前可见且已登记的范围。</p><el-alert v-if="error" :title="error" type="error" :closable="false"/><div v-loading="loading"><template v-if="evidence"><h2>{{evidence.reference?.name || '资产'}}</h2><el-descriptions :column="2" border><el-descriptions-item label="资产类型">{{evidence.assetType}}</el-descriptions-item><el-descriptions-item label="资产编号">{{evidence.assetId}}</el-descriptions-item></el-descriptions><p>{{evidence.notice}}</p><h3>可核对的引用</h3><ul><li v-for="r in evidence.references || []" :key="r.href"><router-link :to="r.href">{{r.name}}</router-link></li></ul><details><summary>查看来源、关系和版本的证据详情</summary><pre>{{JSON.stringify(evidence,null,2)}}</pre></details></template></div><router-link to="/bi-admin/ai-assistant">返回数据资产助手</router-link></div></template>
<script setup lang="ts">
import{ref,watch,onMounted}from'vue'
import{useRoute}from'vue-router'
import{getAiAssetEvidence}from'@/api/bi/aiRun'
import{unwrapBiData}from'@/api/bi/response'
interface Evidence {assetType:string;assetId:number;notice:string;reference?:{name:string};references?:{name:string;href:string}[]}
const route=useRoute(),evidence=ref<Evidence>(),error=ref(''),loading=ref(false)
let generation=0
async function load(){const current=++generation;loading.value=true;error.value='';evidence.value=undefined;try{const id=Number(route.params.id);if(!Number.isSafeInteger(id)||id<1)throw new Error('invalid');const result=unwrapBiData(await getAiAssetEvidence(String(route.params.type),id));if(current===generation)evidence.value=result as unknown as Evidence}catch{if(current===generation)error.value='证据不可用：资产不存在、权限已变化或超出当前支持范围。'}finally{if(current===generation)loading.value=false}}
onMounted(load);watch(()=>[route.params.type,route.params.id],load)
</script><style scoped>.evidence{padding:28px;max-width:1200px;margin:auto}pre{white-space:pre-wrap;overflow-wrap:anywhere}p{color:var(--el-text-color-secondary)}</style>
