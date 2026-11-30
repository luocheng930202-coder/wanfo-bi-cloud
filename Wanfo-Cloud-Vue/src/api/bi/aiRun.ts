import type {AiPlanFilter} from '@/utils/aiQueryPlan'
import request from '@/utils/request'

import {getToken} from '@/utils/auth'

import {AiConversationEventDecoder} from '@/utils/aiConversationEvents'

import {toAiRunPayload,type AiQuestion} from '@/utils/aiRunPayload'

export const aiRunProviders = () => request({url:'/bi/ai/runs/providers',method:'get'})

export const aiRunHistory = () => request({url:'/bi/ai/runs',method:'get'})

export const startAiRun = (data:AiQuestion) => request({url:'/bi/ai/runs',method:'post',data:toAiRunPayload(data),timeout:100000})

export const cancelAiRun = (id:string) => request({url:`/bi/ai/runs/${id}/cancel`,method:'post'})



export const searchAiAssets = (query:string) => request({url:'/bi/ai/runs/assets',method:'get',params:{query}})



export const getAiAssetEvidence = (type:string,id:number) => request({url:`/bi/ai/runs/assets/${encodeURIComponent(type)}/${id}`,method:'get'})



export const listAiConversations = () => request({url:'/bi/ai/conversations',method:'get'})

export const createAiConversation = () => request({url:'/bi/ai/conversations',method:'post'})

export const getAiConversation = (id:string) => request({url:`/bi/ai/conversations/${encodeURIComponent(id)}`,method:'get',timeout:60000})

export const deleteAiConversation = (id:string) => request({url:`/bi/ai/conversations/${encodeURIComponent(id)}`,method:'delete'})

export const sendAiConversation = (id:string,data:{expectedVersion:number;request:AiQuestion}) => request({url:`/bi/ai/conversations/${encodeURIComponent(id)}/messages`,method:'post',data:{...data,request:toAiRunPayload(data.request)},timeout:100000})



const conversationUrl=(suffix:string)=>`${String(import.meta.env.VITE_APP_BASE_API||'').replace(/\/$/,'')}/bi/ai/conversations${suffix}`

const conversationHeaders=()=>{const token=getToken();return {'Content-Type':'application/json',Accept:'text/event-stream, application/json',...(token?{Authorization:`Bearer ${token}`}:{})}}

export async function aiConversationEventsSupported():Promise<boolean>{

 const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),3000)

 try{const response=await fetch(conversationUrl('/capabilities'),{headers:conversationHeaders(),credentials:'same-origin',signal:controller.signal});if(!response.ok)return false;const result=await response.json();return result.code===200&&result.data?.events===true}catch{return false}finally{clearTimeout(timer)}

}

export async function streamAiConversation<T>(id:string,data:{expectedVersion:number;request:AiQuestion},onPhase:(phase:string)=>void):Promise<T>{

 const controller=new AbortController();const timer=setTimeout(()=>controller.abort(),100000)

 let reader:ReadableStreamDefaultReader<Uint8Array>|undefined

 try{

  const response=await fetch(conversationUrl(`/${encodeURIComponent(id)}/events`),{method:'POST',headers:conversationHeaders(),credentials:'same-origin',body:JSON.stringify({...data,request:toAiRunPayload(data.request)}),signal:controller.signal})

  if(!response.ok||!response.headers.get('Content-Type')?.includes('text/event-stream')||!response.body)throw new Error('会话事件服务不可用')

  reader=response.body.getReader();const text=new TextDecoder('utf-8',{fatal:true});const decoder=new AiConversationEventDecoder()

  while(true){const chunk=await reader.read();if(chunk.done)break;for(const event of decoder.push(text.decode(chunk.value,{stream:true}))){

   if(event.type==='phase'){const phase=(event.data as {phase?:unknown})?.phase;if(typeof phase==='string')onPhase(phase)}

   if(event.type==='failed')throw new Error('会话请求未完成')

   if(event.type==='completed'){const result=event.data as {conversation?:{id?:string};answer?:{id?:string}};if(result.conversation?.id!==id||result.answer?.id!==data.request.id)throw new Error('会话结果标识不一致');return event.data as T}

  }}

  throw new Error('连接结束但未收到完成事件，请刷新会话核对')

 }catch(error){throw error} // A lost stream never replays or implicitly cancels a saved personal conversation request.

 finally{clearTimeout(timer);try{await reader?.cancel()}catch{/* disconnected */}}

}


export const resolveAiAsset = (question:string) => request({url:'/bi/ai/route',method:'post',data:{question}})

export const aiQueryFields=(id:number)=>request({url:`/bi/ai/query-plan/${id}/fields`,method:'get'})
export const validateAiQueryPlan=(data:{datasetId:number;dimension?:string;measure?:string;aggregation?:string;dimensions?:string[];measures?:{field:string;aggregation:string}[];sortMeasureIndex?:number;limit:number;filters?:AiPlanFilter[];sortOrder?:string})=>request({url:'/bi/ai/query-plan',method:'post',data})

export const executeAiQueryPlan=(ticket:string)=>request({url:`/bi/ai/query-plan/${encodeURIComponent(ticket)}/execute`,method:'post',timeout:30000})

export const listPersonalContext=()=>request({url:'/bi/ai/personal-context',method:'get'})
export const savePersonalContext=(id:string|undefined,data:unknown)=>request({url:'/bi/ai/personal-context'+(id?'/'+encodeURIComponent(id):''),method:id?'put':'post',data})
export const deletePersonalContext=(id:string,version:number)=>request({url:'/bi/ai/personal-context/'+encodeURIComponent(id),method:'delete',params:{version}})

export const proposeAiQueryPlan=(data:{providerId:number;datasetId:number;question:string})=>request({url:'/bi/ai/query-plan/propose',method:'post',data,timeout:100000})

export const explainAiQuerySnapshot=(snapshotId:string,data:{id:string;providerId:number;question:string})=>request({url:`/bi/ai/query-plan/${encodeURIComponent(snapshotId)}/explain`,method:'post',data,timeout:100000})

export const aiMetricQueryOptions=(id:number)=>request({url:`/bi/ai/query-plan/metric/${id}`,method:'get'})
export const prepareAiMetricQuery=(id:number,data:{dimension?:string;limit:number;filters?:AiPlanFilter[];sortOrder?:string})=>request({url:`/bi/ai/query-plan/metric/${id}`,method:'post',data})



export const sendAiDialogue=(id:string,data:{expectedVersion:number;id:string;providerId:number;question:string;intent:string;assetType?:string;assetId?:number;useKnowledge?:boolean;useMemory?:boolean;useSharedKnowledge?:boolean;knowledgeSpaceId?:string})=>request({url:`/bi/ai/conversations/${encodeURIComponent(id)}/dialogue`,method:'post',data,timeout:100000})
export const executeAiDialogue=(id:string,data:{expectedVersion:number;ticket:string;question:string})=>request({url:`/bi/ai/conversations/${encodeURIComponent(id)}/dialogue/execute`,method:'post',data,timeout:100000})

export const listAiRelationshipContracts=(datasetId:number)=>request({url:'/bi/ai/relationship-contracts',method:'get',params:{datasetId},timeout:30000})
export const saveAiRelationshipContract=(id:string|undefined,data:unknown)=>request({url:'/bi/ai/relationship-contracts'+(id?'/'+encodeURIComponent(id):''),method:id?'put':'post',data,timeout:30000})

export const observeAiRelationshipContract=(id:string,data:{expectedVersion:number;confirmed:boolean})=>request({url:'/bi/ai/relationship-contracts/'+encodeURIComponent(id)+'/observe',method:'post',data,timeout:60000})

export const listAiRelationshipReviews=(contract:string,expectedVersion:number)=>request({url:'/bi/ai/relationship-contracts/'+encodeURIComponent(contract)+'/reviews',method:'get',params:{expectedVersion},timeout:30000})
export const submitAiRelationshipReview=(contract:string,data:{requestId:string;expectedVersion:number;confirmed:boolean;note:string})=>request({url:'/bi/ai/relationship-contracts/'+encodeURIComponent(contract)+'/reviews',method:'post',data,timeout:60000})
export const withdrawAiRelationshipReview=(contract:string,id:string,data:{expectedVersion:number;confirmed:boolean})=>request({url:'/bi/ai/relationship-contracts/'+encodeURIComponent(contract)+'/reviews/'+encodeURIComponent(id)+'/withdraw',method:'post',data,timeout:30000})

export const relationshipReviewCandidates=(query:string)=>request({url:'/bi/ai/relationship-reviews/candidates',method:'get',params:{query},timeout:30000})
export const assignRelationshipReview=(contract:string,id:string,data:unknown)=>request({url:'/bi/ai/relationship-contracts/'+encodeURIComponent(contract)+'/reviews/'+encodeURIComponent(id)+'/assignment',method:'post',data,timeout:30000})
export const relationshipReviewOwnerStatus=(contract:string,id:string,expectedVersion:number)=>request({url:'/bi/ai/relationship-contracts/'+encodeURIComponent(contract)+'/reviews/'+encodeURIComponent(id)+'/decision-status',method:'get',params:{expectedVersion},timeout:30000})
export const relationshipReviewInbox=()=>request({url:'/bi/ai/relationship-reviews/inbox',method:'get',timeout:30000})
export const decideRelationshipReview=(id:string,data:unknown)=>request({url:'/bi/ai/relationship-reviews/'+encodeURIComponent(id)+'/decision',method:'post',data,timeout:60000})




export const getAiDeliveryStatus=(sessionId:string,requestId:string)=>request({url:`/bi/ai/conversations/${encodeURIComponent(sessionId)}/requests/${encodeURIComponent(requestId)}`,method:"get",timeout:60000})

export const getAiDeliveryEvents=(sessionId:string,requestId:string,after:number)=>request({url:`/bi/ai/conversations/${encodeURIComponent(sessionId)}/requests/${encodeURIComponent(requestId)}/events`,method:'get',params:{after},timeout:60000})
export const cancelAiDelivery=(sessionId:string,requestId:string)=>request({url:`/bi/ai/conversations/${encodeURIComponent(sessionId)}/requests/${encodeURIComponent(requestId)}/cancel`,method:'post',timeout:60000})

export const listAiPendingPlans=(session:string)=>request({url:`/bi/ai/conversations/${encodeURIComponent(session)}/dialogue/plans`,method:'get',timeout:60000})
export const restoreAiPendingPlan=(session:string,id:string)=>request({url:`/bi/ai/conversations/${encodeURIComponent(session)}/dialogue/plans/${encodeURIComponent(id)}`,method:'get',timeout:60000})
export const saveAiPendingPlan=(session:string,data:{expectedVersion:number;id:string;ticket:string;question:string})=>request({url:`/bi/ai/conversations/${encodeURIComponent(session)}/dialogue/plans`,method:'post',data,timeout:60000})
export const cancelAiPendingPlan=(session:string,id:string)=>request({url:`/bi/ai/conversations/${encodeURIComponent(session)}/dialogue/plans/${encodeURIComponent(id)}/cancel`,method:'post',timeout:60000})


export const planAiAggregateJoin=(data:unknown)=>request({url:'/bi/ai/aggregate-joins/plan',method:'post',data,timeout:60000})
export const executeAiAggregateJoin=(ticket:string)=>request({url:'/bi/ai/aggregate-joins/execute',method:'post',data:{ticket,confirmed:true},timeout:60000})
