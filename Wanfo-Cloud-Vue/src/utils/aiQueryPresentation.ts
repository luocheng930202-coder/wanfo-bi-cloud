export interface PeriodComparison {kind:string;mode?:'grouped';dimension?:string;maxGroups?:number;dateField:string;currentStart:string;currentEndExclusive:string;previousStart:string;previousEndExclusive:string;currentDays:number;previousDays:number;notice:string;currentPlan:unknown;previousPlan:unknown}
export interface QuerySnapshot {references?:string[];relationshipAssessment?:unknown;columnLabels?:Record<string,string>;kind?:string;comparison?:PeriodComparison;snapshotId?:string;columns:string[];rows:Record<string,unknown>[];limitReached:boolean;reference:string;notice:string}
/** A chart is a view of exactly the returned rows, never an additional query or inferred total. */
export function chartRows(snapshot:QuerySnapshot){
 const legacy=snapshot.columns.includes('group_value')&&snapshot.columns.includes('measure_value')
 const group=legacy?'group_value':'group_1';const measure=legacy?'measure_value':'measure_1'
 if(snapshot.columns.length!==2||!snapshot.columns.includes(group)||!snapshot.columns.includes(measure)||!snapshot.rows.length)return []
 if(snapshot.rows.some(r=>typeof r[measure]!=='number'||!Number.isFinite(r[measure])||Math.abs(r[measure] as number)>Number.MAX_SAFE_INTEGER))return []
 const max=Math.max(...snapshot.rows.map(r=>Math.abs(r[measure] as number)),1)
 return snapshot.rows.map((r,index)=>({key:index,label:r[group]==null?'（空值）':String(r[group]),value:r[measure] as number,width:Math.abs(r[measure] as number)/max*50,left:(r[measure] as number)<0?50-Math.abs(r[measure] as number)/max*50:50}))
}
export function snapshotCsv(snapshot:QuerySnapshot){
 const cell=(value:unknown)=>{let text=value==null?'':String(value);if(typeof value==='string'&&/^[\s\u0000-\u001f\u007f\u200b-\u200f\u202a-\u202e\u2060]*[=+\-@\t\r]/.test(text))text="'"+text;return '"'+text.replaceAll('"','""')+'"'}
 return '\uFEFF'+[snapshot.columns.map(col=>snapshot.columnLabels?.[col]||col),...snapshot.rows.map(row=>snapshot.columns.map(col=>row[col]))].map(row=>row.map(cell).join(',')).join('\r\n')
}

export const queryColumnLabels:Record<string,string>={group_value:'分组',measure_value:'分析值',current_value:'本期',previous_value:'对照期',change_value:'差额',change_percent:'变化率（%）'}
/** Comparison rows remain decimal strings; draw only finite, modest-precision values. */
export function comparisonBars(snapshot:QuerySnapshot){
 if(snapshot.kind!=='comparison'||!snapshot.rows.length||snapshot.limitReached)return []
 const grouped=snapshot.comparison?.mode==='grouped';if(grouped?snapshot.rows.length>20:snapshot.rows.length!==1)return []
 const keys=['current_value','previous_value'] as const
 const entries=snapshot.rows.flatMap(row=>keys.map(key=>({label:grouped?`${row.group_value==null?'（空值）':String(row.group_value)} · ${queryColumnLabels[key]}`:queryColumnLabels[key],value:row[key]})))
 const values=entries.map(entry=>entry.value);if(values.some(value=>typeof value!=='string'||!/^[-]?[0-9]+(?:\.[0-9]+)?$/.test(value)||value.replace(/[-.]/g,'').replace(/^0+/,'').length>15||!Number.isFinite(Number(value))||Math.abs(Number(value))>Number.MAX_SAFE_INTEGER))return []
 const max=Math.max(...values.map(value=>Math.abs(Number(value))),1)
 return entries.map((entry,index)=>{const value=Number(entry.value);const width=Math.abs(value)/max*50;return {key:index,label:entry.label,value,width,left:value<0?50-width:50}})
}
