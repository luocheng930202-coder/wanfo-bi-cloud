import {parseAiRelationshipAssessment} from './aiRelationshipAssessment'
/** Convert only a complete server-validated dataset preview; the server ticket remains authoritative. */
export function manualDialoguePlan(raw:Record<string,unknown>){
 const aggregates=['SUM','AVG','MIN','MAX','COUNT','COUNT_DISTINCT']
 if(raw.status!=='validated'||typeof raw.ticket!=='string'||!raw.ticket.trim()||raw.ticket.length>100||raw.metricId!=null&&(!Number.isSafeInteger(raw.metricId)||Number(raw.metricId)<1||!Number.isSafeInteger(raw.publishedVersion)||Number(raw.publishedVersion)<1)||typeof raw.datasetId!=='number'||!Number.isSafeInteger(raw.datasetId)||raw.datasetId<1||typeof raw.dimension!=='string'||typeof raw.measure!=='string'||typeof raw.aggregation!=='string'||(!aggregates.includes(raw.aggregation)&&raw.aggregation!=='')||typeof raw.limit!=='number'||!Number.isInteger(raw.limit)||raw.limit<1||raw.limit>100||typeof raw.sortOrder!=='string'||!['','ASC','DESC'].includes(raw.sortOrder)||typeof raw.notice!=='string'||!Array.isArray(raw.filters)||raw.filters.length>5)throw new Error('手动计划格式不完整，请重新校验。')
 const dimensions=raw.dimensions==null?[]:raw.dimensions,measures=raw.measures==null?[]:raw.measures
 if(!Array.isArray(dimensions)||dimensions.length>3||dimensions.some(d=>typeof d!=='string'||!d)||new Set(dimensions).size!==dimensions.length||!Array.isArray(measures)||measures.length>3)throw new Error('多维计划格式不完整')
 const multi=dimensions.length>0||measures.length>0
 if(raw.metricId!=null&&(multi||raw.sortOrder!==''))throw new Error('指标计划不可覆盖发布口径')
 if(multi&&(raw.dimension!==''||raw.measure!==''||raw.aggregation!==''||!measures.length))throw new Error('不可混用计划格式')
 const specs=measures.map(m=>{if(!m||typeof m!=='object'||Array.isArray(m)||Object.keys(m).some(k=>!['field','aggregation'].includes(k))||typeof m.field!=='string'||!m.field||!aggregates.includes(m.aggregation))throw new Error('度量口径不完整');return {field:m.field as string,aggregation:m.aggregation as string}})
 if(new Set(specs.map(m=>JSON.stringify(m))).size!==specs.length)throw new Error('度量口径重复')
 const index=raw.sortMeasureIndex==null?0:raw.sortMeasureIndex
 if(typeof index!=='number'||!Number.isInteger(index)||index<0||index>=(multi?specs.length:1)||index!==0&&!raw.sortOrder)throw new Error('排序度量回执无效')
 const filters=raw.filters.map((item:unknown)=>{
  if(!item||typeof item!=='object'||Array.isArray(item))throw new Error('筛选回执不完整，请重新校验。')
  const f=item as Record<string,unknown>,empty=['IS_NULL','IS_NOT_NULL'].includes(String(f.operator))
  if(Object.keys(f).some(k=>!['field','operator','value'].includes(k))||typeof f.field!=='string'||!f.field||typeof f.operator!=='string'||!['EQ','NE','GT','GTE','LT','LTE','LIKE','IS_NULL','IS_NOT_NULL'].includes(f.operator)||(empty?f.value!=null&&f.value!=='':typeof f.value!=='string'||f.value.length>200))throw new Error('筛选回执不完整，请重新校验。')
  return {field:f.field,operator:f.operator,value:f.value as string|null|undefined}
 })
 if(!multi&&(!raw.measure||!aggregates.includes(raw.aggregation)))throw new Error('单值口径缺失')
 return {executionRequestId:typeof raw.executionRequestId==='string'?raw.executionRequestId:undefined,relationshipAssessment:parseAiRelationshipAssessment(raw.relationshipAssessment),sortMeasureIndex:index,dimensions:[...dimensions] as string[],measures:specs,ticket:raw.ticket,metricId:raw.metricId,publishedVersion:raw.publishedVersion,assetType:raw.metricId==null?'dataset':'metric',assetId:raw.metricId??raw.datasetId,question:`手动分析：${raw.metricId==null?'数据集':'已发布指标'} #${raw.metricId??raw.datasetId}（口径与筛选见本轮结构化计划）`,dimension:raw.dimension,measure:raw.measure,aggregation:raw.aggregation,sortOrder:raw.sortOrder,limit:raw.limit,filters,notice:raw.notice+' 此计划来自手动字段选择，不调用模型；确认后才取数并保存到当前个人会话。'}
}
export function dialogueNeedsModel(intent:string){return intent!=='refine'}
