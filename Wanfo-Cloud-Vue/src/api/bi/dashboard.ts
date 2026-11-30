import request from '@/utils/request'
import {queryCancellationHeaders} from '@/utils/biQueryCancellation'
import { notifyBiSaved } from '@/utils/biThumbnail'
import type { BiResult as AjaxResult } from './response'
import type { GrantPrincipal, ResourceGrant } from './datasource'
import type { ChartResult, ChartDefinition, QueryModel } from './chart'
export interface DashboardAppearance {glowIntensity?:number|null;visualPreset?:'standard'|'tech-blue-v1'|'hologram-ice-v1'|null;theme:'light'|'dark';background:string;backgroundImage?:string;cardBackground:string;textColor:string;borderColor:string;palette:'business'|'ocean'|'warm';titleSize:number;radius:number;decimals:number;grouping:boolean}
export interface NumberFormat {mode:'number'|'percent';scale:'none'|'thousand'|'wan'|'million'|'yi';decimals:number;grouping:boolean;fixed:boolean;prefix:string;suffix:string;nullText:string}
export interface Threshold {op:'GT'|'GTE'|'LT'|'LTE'|'EQ'|'NE';value:string;color:string}
export interface MetricStyle {key:string;format?:NumberFormat|null;rules:Threshold[]}
export interface PanelMotion {preset:'none'|'fade'|'rise'|'pulse'|'scan';durationMs:number;delayMs:number;enabled:boolean;numberRoll:boolean}
export interface PanelStyle {motion?:PanelMotion|null;fontSize?:number|null;textColor?:string|null;transparent?:boolean|null;metrics?:MetricStyle[];numberFormat?:NumberFormat|null;showTitle:boolean;titleAlign:'left'|'center'|'right'}
export type ComponentType = 'chart'|'kpi'|'scene3d'|'text'|'image'|'border'|'line'|'container'|'clock'|'video'
export const CLOCK_FORMATS = ['HH:mm:ss','HH:mm','YYYY-MM-DD','YYYY-MM-DD HH:mm','YYYY-MM-DD HH:mm:ss'] as const
export type ClockFormat = typeof CLOCK_FORMATS[number]
export interface Decoration {color:string;stroke:number;pattern:'solid'|'dashed'|'dotted';radius:number;direction:'horizontal'|'vertical'}
export interface ContainerStyle {background:string;borderColor:string;stroke:number;radius:number;padding:number}
export interface Scene3DConfig {
  /** Missing version is accepted as the legacy mode-only payload (v1). */
  schemaVersion?:number
  mode:'map'|'building'|'chart'|'model'
  cameraPreset?:'orbit'|'top'|'front'
  fallbackMode?:'poster'
  rotateEnabled?:boolean
  zoomEnabled?:boolean
  /** Server sets enabled=false when it safely degrades an unknown/invalid scene. */
  enabled?:boolean
  fallbackReason?:string|null
}
export interface ResolvedScene3DConfig extends Scene3DConfig {schemaVersion:1;cameraPreset:'orbit'|'top'|'front';fallbackMode:'poster';rotateEnabled:boolean;zoomEnabled:boolean;enabled:boolean}
export function resolveScene3DConfig(value?:Partial<Scene3DConfig>|null):ResolvedScene3DConfig {
  const safeFallback=(fallbackReason:string):ResolvedScene3DConfig=>({schemaVersion:1,mode:'building',cameraPreset:'orbit',fallbackMode:'poster',rotateEnabled:false,zoomEnabled:false,enabled:false,fallbackReason})
  if(!value)return {schemaVersion:1,mode:'building',cameraPreset:'orbit',fallbackMode:'poster',rotateEnabled:true,zoomEnabled:true,enabled:true}
  if(value.schemaVersion!=null && value.schemaVersion!==1)return safeFallback('场景配置版本暂不支持，已显示安全预览')
  if(!['map','building','chart','model'].includes(String(value.mode)))return safeFallback('场景类型无效，已显示安全预览')
  if(value.cameraPreset!=null && !['orbit','top','front'].includes(value.cameraPreset))return safeFallback('场景视角无效，已显示安全预览')
  if(value.fallbackMode!=null && value.fallbackMode!=='poster')return safeFallback('场景降级策略不受支持，已显示安全预览')
  return {schemaVersion:1,mode:value.mode as Scene3DConfig['mode'],cameraPreset:value.cameraPreset || 'orbit',fallbackMode:'poster',rotateEnabled:value.rotateEnabled!==false,zoomEnabled:value.zoomEnabled!==false,enabled:value.enabled!==false,fallbackReason:value.fallbackReason || undefined}
}
export interface MediaConfig {assetId?:string|null;fit:'contain'|'cover';autoplay:boolean;loop:boolean}
export interface ModelConfig {assetId?:string|null;nodeField:string;valueField:string;alertAbove?:number|null;normalColor:string;alertColor:string;autoRotate:boolean;playAnimation:boolean}
export interface PanelContent {navigation?:import('@/utils/biDashboardNavigation').DashboardNavigation;media?:MediaConfig;model?:ModelConfig;container?:ContainerStyle;decoration?:Decoration;scene3d?:Scene3DConfig;text?:string|null;image?:string|null}
export type PanelChartConfig = Pick<QueryModel,'dimensions'|'metrics'> & {type:ChartDefinition['type'];orderBys:NonNullable<QueryModel['orderBys']>;limit:number;filterTree?:QueryModel['filterTree']}
export interface Panel { parentKey?:string;hidden?:boolean;groupKey?:string;key:string;chartId?:number|null;title:string;x:number;y:number;w:number;h:number;componentType?:ComponentType;style?:PanelStyle;content?:PanelContent;locked?:boolean;chartConfig?:PanelChartConfig }
export type PanelLayout = Pick<Panel,'key'|'x'|'y'|'w'|'h'|'locked'|'componentType'|'groupKey'|'hidden'|'parentKey'|'content'|'style'>
export type FilterValue = string | number | [string|number|null,string|number|null] | null
export interface FilterTarget {panel:string;field:string;valueType?:string}
export interface FilterControl {key:string;label:string;type:'text'|'enum'|'number'|'date';defaultValue:FilterValue;targets:FilterTarget[]}
export interface DashboardLink {key:string;sourcePanel:string;sourceField:string;targets:FilterTarget[]}
export interface DashboardInteraction {controls:FilterControl[];links:DashboardLink[]}
export interface DrillPathSegment { field: string; value: string | number | null }
export interface DashboardInput {filters:Record<string,FilterValue>;links:Record<string,string|number|null>;drills?:Record<string,DrillPathSegment[]>}
export interface ViewControl {key:string;label:string;type:FilterControl['type'];defaultValue:FilterValue}
export interface ScreenScene {width:number;height:number;fit:'contain'|'width'|'none';refreshSeconds?:number}
export interface DashboardDefinition {schemaVersion:1;name:string;panels:Panel[];kind?:'dashboard'|'screen';layout?:'grid'|'absolute';scene?:ScreenScene;appearance?:DashboardAppearance;interaction?:DashboardInteraction}
export interface DashboardSummary {id:number;name:string;version:number;published:boolean;kind?:string;updateTime?:string;coverUrl?:string;resourceActions:string[]}
export interface ViewPanel {parentKey?:string;key:string;title:string;type:ChartDefinition['type'];x:number;y:number;w:number;h:number;componentType?:ComponentType;dataBound?:boolean;style?:PanelStyle;content?:PanelContent;drillFields?:string[]}
export interface DashboardView {id:number;name:string;revision:number;panels:ViewPanel[];kind?:'dashboard'|'screen';layout?:'grid'|'absolute';scene?:ScreenScene;appearance?:DashboardAppearance;controls?:ViewControl[];links?:{key:string;sourcePanel:string}[]}
export interface PanelResult {data:ChartResult;presentation:{style?:ChartDefinition['style'];advanced?:ChartDefinition['advanced'];type:ChartDefinition['type'];dimensions:string[];metrics:string[];fieldLabels?:Record<string,string>;queryDimensions?:QueryModel['dimensions'];queryMetrics?:QueryModel['metrics'];pivotRowFields?:string[];pivotColFields?:string[];drillFields?:string[];drillPath?:DrillPathSegment[];drillLevel?:number;canDrillDown?:boolean}}
export const listDashboards=():Promise<AjaxResult<DashboardSummary[]>>=>request({url:'/bi/dashboard'})
export const getDashboardDraft=(id:number):Promise<AjaxResult<{id:number;version:number;definition:DashboardDefinition;published:boolean;resourceActions?:string[]}>>=>request({url:`/bi/dashboard/${id}/draft`})
export const saveDashboard=(definition:DashboardDefinition,id?:number,version?:number):Promise<AjaxResult<{id:number;version:number}>>=>request({url:id?`/bi/dashboard/${id}`:'/bi/dashboard',method:id?'put':'post',data:{definition,version}}).then((response:AjaxResult<{id:number;version:number}>)=>{notifyBiSaved('dashboard',response.data.id);return response})
export const publishDashboard=(id:number,version:number):Promise<AjaxResult<{version:number;revision:number}>>=>request({url:`/bi/dashboard/${id}/publish`,method:'post',data:{version}})
export const unpublishDashboard=(id:number,version:number):Promise<AjaxResult<{version:number}>>=>request({url:`/bi/dashboard/${id}/unpublish`,method:'post',data:{version}})
export const deleteDashboard=(id:number):Promise<AjaxResult>=>request({url:`/bi/dashboard/${id}`,method:'delete'})
export const getDashboardView=(id:number):Promise<AjaxResult<DashboardView>>=>request({url:`/bi/dashboard/${id}/view`})
export const dashboardPanelData=(id:number,key:string,revision:number,input?:DashboardInput,signal?:AbortSignal):Promise<AjaxResult<PanelResult>>=>request({url:`/bi/dashboard/${id}/panels/${encodeURIComponent(key)}/data`,method:'post',params:{revision},data:input,timeout:60000,signal,headers:queryCancellationHeaders(signal)})
export const searchDashboardPrincipals=(query=''):Promise<AjaxResult<GrantPrincipal[]>>=>request({url:'/bi/dashboard/principals',params:{query}})
export const listDashboardGrants=(id:number):Promise<AjaxResult<ResourceGrant[]>>=>request({url:`/bi/dashboard/${id}/grants`})
export const grantDashboard=(id:number,principalId:number,action:string):Promise<AjaxResult>=>request({url:`/bi/dashboard/${id}/grants`,method:'post',data:{principalId,action}})
export const revokeDashboardGrant=(id:number,principalId:number,action:string):Promise<AjaxResult>=>request({url:`/bi/dashboard/${id}/grants/${principalId}/${action}`,method:'delete'})

export const dashboardControlOptions=(id:number,key:string,revision:number,input:DashboardInput):Promise<AjaxResult<{values:(string|number)[];truncated:boolean}>>=>request({url:`/bi/dashboard/${id}/controls/${encodeURIComponent(key)}/options`,method:'post',params:{revision},data:input,timeout:60000})

export const previewDashboard=(definition:DashboardDefinition,input:DashboardInput,id?:number,version?:number):Promise<AjaxResult<{view:DashboardView;payloads:Record<string,PanelResult>}>>=>request({url:id?`/bi/dashboard/${id}/preview`:'/bi/dashboard/preview',method:'post',data:{definition,input,version},timeout:60000})
export const previewDashboardOptions=(key:string,definition:DashboardDefinition,input:DashboardInput,id?:number,version?:number):Promise<AjaxResult<{values:(string|number)[];truncated:boolean}>>=>request({url:id?`/bi/dashboard/${id}/preview/options/${encodeURIComponent(key)}`:`/bi/dashboard/preview/options/${encodeURIComponent(key)}`,method:'post',data:{definition,input,version},timeout:60000})

export const uploadDashboardMedia=(kind:'video'|'model',file:File)=>{const data=new FormData();data.append('kind',kind);data.append('file',file);return request({url:'/bi/dashboard-media',method:'post',data,headers:{'Content-Type':'multipart/form-data',repeatSubmit:false},timeout:120000})}
export const getDashboardMedia=(id:string,dashboardId?:number,draft=false,signal?:AbortSignal)=>request({url:'/bi/dashboard-media/'+encodeURIComponent(id)+'/content',params:{dashboardId,draft},responseType:'blob',signal,timeout:120000})

export const dashboardMediaAccess=(id:string,dashboardId?:number,draft=false)=>request({url:'/bi/dashboard-media/'+encodeURIComponent(id)+'/access',params:{dashboardId,draft},timeout:10000})
export const listDashboardMedia=(kind:'video'|'model')=>request({url:'/bi/dashboard-media',params:{kind}})
