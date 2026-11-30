export interface AiPlanFilter {field:string;operator:string;value:string}
/** Never execute a legacy preview that silently discarded (or added) runtime conditions. */
export function assertQueryFiltersEcho(expected:readonly AiPlanFilter[],actual:unknown){
 if(actual===undefined&&expected.length===0)return
 const normalize=(raw:unknown)=>{if(!Array.isArray(raw)||raw.length>5)throw new Error('筛选回执不可用');return raw.map(item=>{if(!item||typeof item!=='object'||typeof item.field!=='string'||typeof item.operator!=='string'||!['EQ','NE','GT','GTE','LT','LTE','LIKE','IS_NULL','IS_NOT_NULL'].includes(item.operator))throw new Error('筛选回执格式不正确');const empty=['IS_NULL','IS_NOT_NULL'].includes(item.operator);if(empty?item.value!=null&&item.value!=='':typeof item.value!=='string'||item.value.length>200)throw new Error('筛选回执值不正确');return {field:item.field,operator:item.operator,value:empty?null:item.value}})}
 if(JSON.stringify(normalize(expected))!==JSON.stringify(normalize(actual)))throw new Error('后端未确认当前筛选，请更新后端并重新校验')
}

/** Ordering must be acknowledged: an old backend must never turn top N into arbitrary N. */
export function assertQueryOrderingEcho(expectedSort:string,expectedLimit:number,actualSort:unknown,actualLimit:unknown){
 if(actualLimit!==expectedLimit||(actualSort??'')!==expectedSort)throw new Error('后端未确认排序或行数限制，请更新后端后重新校验')
}
