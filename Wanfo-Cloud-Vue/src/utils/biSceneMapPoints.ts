import type {MapPoint,SceneMapRegion} from './biSceneMap'
export interface SceneSchoolPoint {id:string;name:string;region:string;longitude:number;latitude:number;value:number|null;details:{label:string;value:string}[];position?:MapPoint}
const details=[['point_purchase_yuan','采购金额（元）'],['point_inventory_yuan','期末库存（元）'],['point_issue_cost_yuan','领用成本（元）'],['point_meal_count','供餐人次'],['point_cost_per_meal_yuan','单餐成本（元）'],['point_period','统计期间']] as const
const finite=(v:unknown)=>typeof v==='number'?Number.isFinite(v)?v:null:typeof v==='string'&&v.trim()!==''&&Number.isFinite(Number(v))?Number(v):null
/** Explicit result aliases define roles. No extra assets, inference or queries. */
export function sceneSchoolPoints(rows:Record<string,unknown>[]){
  const points:SceneSchoolPoint[]=[],seen=new Set<string>(),duplicate=new Set<string>();let invalid=0
  if(rows.length>1000)return {points,scope:undefined,invalid:rows.length,duplicates:0,error:'学校点位超过1000条，请缩小查询范围'}
  const scopes=new Set<string>()
  for(const row of rows){
    const id=typeof row.point_id==='string'?row.point_id.trim():'',name=typeof row.point_label==='string'?row.point_label.trim():'',region=String(row.point_region ?? '')
    const longitude=finite(row.point_longitude),latitude=finite(row.point_latitude)
    if(!id || id.length>100 || !name || name.length>200 || !/^\d{6}$/.test(region) || longitude===null || latitude===null || Math.abs(longitude)>180 || Math.abs(latitude)>90){invalid++;continue}
    scopes.add(region)
    if(seen.has(id)){duplicate.add(id);continue}seen.add(id)
    points.push({id,name,region,longitude,latitude,value:finite(row.point_value),details:details.flatMap(([key,label])=>{const value=row[key];return typeof value==='number'&&Number.isFinite(value)||typeof value==='string'&&value.length<=100?[{label,value:String(value)}]:[]})})
  }
  if(scopes.size>1)return {points:[],scope:undefined,invalid,duplicates:duplicate.size,error:'点位包含多个行政区，请先选择一个区县'}
  const valid=points.filter(p=>!duplicate.has(p.id))
  return {points:valid,scope:scopes.values().next().value as string|undefined,invalid,duplicates:duplicate.size,error:rows.length&&!valid.length?'学校点位字段不完整或标识重复，请检查绑定表格的point_*结果别名':''}
}
function inRing([x,y]:MapPoint,ring:MapPoint[]){
  let inside=false
  for(let i=0,j=ring.length-1;i<ring.length;j=i++){
    const a=ring[i],b=ring[j]
    if((a[1]>y)!==(b[1]>y) && x<(b[0]-a[0])*(y-a[1])/(b[1]-a[1])+a[0])inside=!inside
  }
  return inside
}
export function projectSchoolPoints(points:SceneSchoolPoint[],regions:SceneMapRegion[]){
  let outside=0
  const projected=points.flatMap(point=>{
    const region=regions.find(r=>r.code===point.region),p=region?.projection
    if(!region || !p){outside++;return []}
    const position:MapPoint=[(point.longitude-p.cx)*p.scale,(point.latitude-p.cy)*p.scale]
    if(!region.polygons.some(poly=>inRing(position,poly[0])&&!poly.slice(1).some(h=>inRing(position,h)))){outside++;return []}
    return [{...point,position}]
  })
  return {points:projected,outside}
}
