import type {DashboardDefinition,Panel} from '@/api/bi/dashboard'
import {exportTemplateFile,parseTemplateFile,applyImportedTemplateLayout,type ScreenTemplateFile} from './biTemplateFiles'
import {validateDashboardBudget} from './biPresentation'
/** Uses the strict portable screen-template protocol; no source bindings or media IDs are transferred. */
export function exportComponentBlock(document:DashboardDefinition,selected:string[]):ScreenTemplateFile{
 if(document.kind!=='screen'||!document.scene)throw Error('业务区块用于自由布局大屏')
 const keys=new Set(selected),panels=document.panels.filter(p=>keys.has(p.key)||!!p.parentKey&&keys.has(p.parentKey)||!!p.groupKey&&document.panels.some(o=>keys.has(o.key)&&o.groupKey===p.groupKey))
 if(!panels.length)throw Error('请先选择需要复用的组件')
 const left=Math.min(...panels.map(p=>p.x)),top=Math.min(...panels.map(p=>p.y)),width=Math.max(320,...panels.map(p=>p.x+p.w-left)),height=Math.max(240,...panels.map(p=>p.y+p.h-top)),included=new Set(panels.map(p=>p.key))
 const block=panels.map(p=>({...JSON.parse(JSON.stringify(p)),x:p.x-left,y:p.y-top,...(p.parentKey&&!included.has(p.parentKey)?{parentKey:undefined}:{})}))
 return exportTemplateFile({...document,name:document.name+' · 业务区块',panels:block,scene:{width,height,fit:'contain',refreshSeconds:0}}) as ScreenTemplateFile
}
export function importComponentBlock(raw:string,document:DashboardDefinition,factory:()=>string=()=>crypto.randomUUID()):Panel[]{
 if(document.kind!=='screen'||!document.scene)throw Error('业务区块用于自由布局大屏')
 const file=parseTemplateFile(raw),copy=applyImportedTemplateLayout(file,document.name,factory)
 const scale=Math.min(1,document.scene.width/file.scene.width,document.scene.height/file.scene.height)
 const offsetX=Math.min(24,Math.max(0,document.scene.width-file.scene.width*scale)),offsetY=Math.min(24,Math.max(0,document.scene.height-file.scene.height*scale))
 const panels:Panel[]=copy.panels.map(p=>({...p,x:Math.round(p.x*scale+offsetX),y:Math.round(p.y*scale+offsetY),w:Math.max(20,Math.round(p.w*scale)),h:Math.max(20,Math.round(p.h*scale)),locked:false,style:{showTitle:true,titleAlign:'left' as const,...p.style,...(p.style?.fontSize?{fontSize:Math.max(10,Math.round(p.style.fontSize*scale))}:{})}}))
 for(const panel of panels)if(panel.x+panel.w>document.scene.width||panel.y+panel.h>document.scene.height)throw Error('区块缩放后越界，请调整画布或减少内容')
 validateDashboardBudget([...document.panels,...panels]);return panels
}
