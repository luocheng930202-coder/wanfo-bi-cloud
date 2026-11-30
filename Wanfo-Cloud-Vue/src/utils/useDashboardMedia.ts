import {ref,shallowRef,watch,onBeforeUnmount,type Ref} from 'vue'
import {getDashboardMedia,dashboardMediaAccess} from '@/api/bi/dashboard'
import {shareDashboardMedia,shareDashboardMediaAccess} from '@/api/bi/share'
export interface MediaContext {dashboardId?:number;draft?:boolean;share?:{token:string;password?:string;revision:number}}
export function useDashboardMedia(id:Ref<string|undefined|null>,context:Ref<MediaContext>){
 const blob=shallowRef<Blob>(),url=ref(''),error=ref(''),loading=ref(false);let epoch=0,controller:AbortController|undefined
 function clear(){if(url.value)URL.revokeObjectURL(url.value);url.value='';blob.value=undefined}
 async function load(){const version=++epoch;controller?.abort();controller=new AbortController();clear();error.value='';if(!id.value)return;loading.value=true;const config=context.value,asset=id.value;try{const value=(config.share?await shareDashboardMedia(config.share.token,asset,config.share.revision,config.share.password,controller.signal):await getDashboardMedia(asset,config.dashboardId,!!config.draft,controller.signal)) as unknown as Blob;if(!(value instanceof Blob)||value.type.includes('json'))throw Error('素材不可用或权限已变化');if(version!==epoch)return;blob.value=value;url.value=URL.createObjectURL(value)}catch{if(version===epoch){clear();error.value='素材加载失败，可能已撤权、版本变化或文件不受支持'}}finally{if(version===epoch)loading.value=false}}
 async function recheck(){if(document.hidden||!id.value||!url.value||loading.value)return;const version=epoch,config=context.value;try{if(config.share)await shareDashboardMediaAccess(config.share.token,id.value,config.share.revision,config.share.password);else await dashboardMediaAccess(id.value,config.dashboardId,!!config.draft)}catch{if(version===epoch){clear();error.value='素材授权已变化，请重新加载当前看板'}}}
 watch(()=>[id.value,context.value.dashboardId,context.value.draft,context.value.share?.token,context.value.share?.password,context.value.share?.revision],load,{immediate:true})
 const timer=window.setInterval(recheck,60000);document.addEventListener('visibilitychange',recheck)
 onBeforeUnmount(()=>{epoch++;controller?.abort();clearInterval(timer);document.removeEventListener('visibilitychange',recheck);clear()})
 return {blob,url,error,loading,reload:load}
}
