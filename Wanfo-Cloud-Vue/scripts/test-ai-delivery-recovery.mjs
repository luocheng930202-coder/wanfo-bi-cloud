import fs from 'node:fs';import assert from 'node:assert/strict';import ts from 'typescript';
const js=ts.transpileModule(fs.readFileSync('src/utils/aiDeliveryRecovery.ts','utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText;
const {parsePendingDelivery,deliveryStatusText,decodeDeliveryEvents}=await import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'));
const id='218e3d51-7481-416a-87c4-56da7b5a8ed8';
assert.deepEqual(parsePendingDelivery(JSON.stringify({sessionId:id,requestId:id,question:'never persist'})),{sessionId:id,requestId:id});
for(const input of [null,'bad','{}','null','{"sessionId":"bad","requestId":"bad"}'])assert.equal(parsePendingDelivery(input),undefined);
assert.ok(deliveryStatusText('INTERRUPTED').includes('不会自动'));assert.ok(deliveryStatusText('COMMITTED').includes('重新校验权限'));assert.ok(deliveryStatusText('UNKNOWN').includes('不要直接重复'));
console.log('PASS: bounded UUID-only recovery marker and uncertain/committed status wording');

assert.ok(deliveryStatusText('PLANNED').includes('尚未取数'));assert.ok(deliveryStatusText('PLANNED').includes('重新核对'));

const event=(sequence,phase='accepted',status='RUNNING',cancelRequested=false)=>({sequence,phase,status,cancelRequested})
const batch=(events,cursor=events.length)=>({id,conversationId:id,cursor,events})
assert.equal(decodeDeliveryEvents(batch([event(1),event(2,'generating_answer')]),id,id,0).cursor,2)
assert.equal(decodeDeliveryEvents(batch([event(3,'stopped','CANCELLED',true)],3),id,id,2).events[0].status,'CANCELLED')
assert.equal(decodeDeliveryEvents(batch([],3),id,id,3).events.length,0)
for(const raw of [batch([event(2)]),batch([event(1)],2),batch([event(1,'private text')]),batch([{...event(1),answer:'private'}]),{...batch([]),id:'other'},batch([event(1,'accepted','UNKNOWN')])])assert.throws(()=>decodeDeliveryEvents(raw,id,id,0))
assert.ok(deliveryStatusText('CANCELLED').includes('外部服务可能'))
console.log('PASS: durable cursor continuity, bounded phases/status, private-field rejection and truthful cancellation wording')
