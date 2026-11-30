<template><section v-if="assessment" aria-label="已登记关联预检"><h4>已登记关联预检</h4><p>唯一性、关联基数和业务粒度尚未认证。</p><p>{{assessment.notice}}</p><ul v-if="assessment.joins.length"><li v-for="join in assessment.joins" :key="join.step">关联{{join.step}} · {{join.joinType}} · 当前可见关联字段：{{join.visibleFields.join('、')||'无'}}<span v-if="join.fieldsTruncated">（仅展示部分可见字段，共{{join.visibleFieldCount}}项）</span>（不证明关联键唯一）</li></ul><p>{{assessment.boundary}}</p></section></template>
<script setup lang="ts">
import {computed} from 'vue'
import {parseAiRelationshipAssessment} from '@/utils/aiRelationshipAssessment'
const props=defineProps<{value:unknown}>()
const assessment=computed(()=>{try{return parseAiRelationshipAssessment(props.value)}catch{return undefined}})
</script>
