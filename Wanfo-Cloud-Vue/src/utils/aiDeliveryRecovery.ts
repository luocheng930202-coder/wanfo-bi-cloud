export interface PendingDelivery {sessionId:string;requestId:string}
const uuid=/^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
export function parsePendingDelivery(raw:string|null):PendingDelivery|undefined {
 try {const value=JSON.parse(raw||'null');return value&&uuid.test(value.sessionId)&&uuid.test(value.requestId)?{sessionId:value.sessionId,requestId:value.requestId}:undefined} catch {return undefined}
}
const statusLabels:Record<string,string>={CANCELLED:'执行端已停止本次请求，未保存本次结果；外部服务可能已经产生用量，不会自动重试。',PLANNED:'原计划生成已结束，尚未取数。恢复不会重新调用模型或复用失效票据；请结束本地等待后，重新核对计划并确认。',RUNNING:'原请求仍在处理，请稍后再次检查。',COMMITTED:'原请求已保存，以下会话已重新校验权限。',FAILED:'原请求已停止，未自动重试。请核对会话后再决定下一步。',INTERRUPTED:'原请求长时间未完成，外部调用结果可能不明确；系统不会自动重复执行。'}
export const deliveryStatusText=(status:string)=>statusLabels[status]||'请求状态暂不明确，请核对会话，不要直接重复发送。'

export interface DeliveryEvent {sequence:number;status:string;phase:string;cancelRequested:boolean}
export const deliveryPhaseText:Record<string,string>={accepted:'已受理',context_ready:'已核对历史来源',answering:'正在处理回答',reading_evidence:'正在读取证据',generating_answer:'正在生成内容',rechecking_evidence:'正在复核权限',planning:'正在生成待确认计划',querying:'正在执行已确认查询',saving:'正在保存结果',saved:'已保存',awaiting_confirmation:'计划处理结束，未取数',stopped:'执行已停止',uncertain:'执行结果尚不明确'}
export function decodeDeliveryEvents(raw:unknown,sessionId:string,requestId:string,after:number):{cursor:number;events:DeliveryEvent[]} {
 const data=raw as {id?:unknown;conversationId?:unknown;cursor?:unknown;events?:unknown}
 if(!data||data.id!==requestId||data.conversationId!==sessionId||!Number.isInteger(data.cursor)||Number(data.cursor)<after||Number(data.cursor)>64||!Array.isArray(data.events)||data.events.length>64)throw new Error('请求进度暂不可读')
 let sequence=after
 const events=data.events.map((raw:unknown)=>{const event=raw as DeliveryEvent;if(!event||Object.keys(event).some(k=>!['sequence','status','phase','cancelRequested'].includes(k))||event.sequence!==++sequence||!['RUNNING','COMMITTED','PLANNED','FAILED','CANCELLED','INTERRUPTED'].includes(event.status)||!Object.prototype.hasOwnProperty.call(deliveryPhaseText,event.phase)||typeof event.cancelRequested!=='boolean')throw new Error('请求进度顺序无效');return {sequence:event.sequence,status:event.status,phase:event.phase,cancelRequested:event.cancelRequested}})
 if(sequence!==data.cursor)throw new Error('请求进度不完整')
 return {cursor:sequence,events}
}
