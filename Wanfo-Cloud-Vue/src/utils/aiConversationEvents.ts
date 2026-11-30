export interface AiConversationEvent {sequence:number;type:'phase'|'completed'|'failed';data:unknown}
/** Incremental SSE decoder. No execution of server/model text, and no automatic replay. */
export class AiConversationEventDecoder {
 private buffer=''
 private sequence=0
 private terminal=false
 push(text:string):AiConversationEvent[]{
  this.buffer=(this.buffer+text).replace(/\r\n/g,'\n')
  if(this.buffer.length>1048576)throw new Error('事件帧超过大小限制')
  const events:AiConversationEvent[]=[]
  let split:number
  while((split=this.buffer.indexOf('\n\n'))>=0){
   const frame=this.buffer.slice(0,split);this.buffer=this.buffer.slice(split+2)
   const lines=frame.split('\n');const data=lines.filter(line=>line.startsWith('data:')).map(line=>line.slice(5).trimStart()).join('\n')
   if(!data)continue
   if(this.terminal)throw new Error('终态后收到额外事件')
   let parsed:AiConversationEvent
   try{parsed=JSON.parse(data) as AiConversationEvent}catch{throw new Error('会话事件JSON格式不正确')}
   const event=lines.find(line=>line.startsWith('event:'))?.slice(6).trim()
   if(!Number.isSafeInteger(parsed.sequence)||parsed.sequence!==this.sequence+1||!['phase','completed','failed'].includes(parsed.type)||event!==parsed.type)throw new Error('会话事件格式或顺序不正确')
   this.sequence=parsed.sequence;this.terminal=parsed.type!=='phase';events.push(parsed)
  }
  return events
 }
}
