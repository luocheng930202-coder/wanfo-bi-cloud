import fs from 'node:fs'
import path from 'node:path'
import {fileURLToPath} from 'node:url'
import ts from 'typescript'
import assert from 'node:assert/strict'
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..')
async function load(file){const js=ts.transpileModule(fs.readFileSync(path.join(root,file),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText;return import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'))}
const {AiConversationEventDecoder:D}=await load('src/utils/aiConversationEvents.ts')
const {toAiRunPayload}=await load('src/utils/aiRunPayload.ts')
const frame=(sequence,type,data)=>`id: ${sequence}\nevent: ${type}\ndata: ${JSON.stringify({sequence,type,data})}\n\n`
let decoder=new D(),events=[],text=new TextDecoder('utf-8',{fatal:true})
for(const byte of new TextEncoder().encode(frame(1,'phase',{phase:'accepted'})+frame(2,'completed',{text:'青竹蓝鲸\nevent: failed'})))events.push(...decoder.push(text.decode(Uint8Array.of(byte),{stream:true})))
assert.equal(events.length,2)
assert.equal(events[1].data.text,'青竹蓝鲸\nevent: failed')
assert.throws(()=>decoder.push(frame(3,'phase',{})))
decoder=new D();events=[]
for(const char of frame(1,'phase',{}).replaceAll('\n','\r\n'))events.push(...decoder.push(char))
assert.equal(events.length,1)
assert.throws(()=>decoder.push(frame(1,'phase',{})))
assert.throws(()=>new D().push('x'.repeat(1048577)))
assert.throws(()=>new D().push('event: completed\ndata: private-invalid-json\n\n'),error=>!error.message.includes('private-invalid-json'))
const wire=JSON.parse(JSON.stringify(toAiRunPayload({id:'test',providerId:1,assetType:'metric',assetId:103,question:'test'})))
assert.equal(wire.metricId,0)
assert.equal(wire.assetId,103)
assert.equal(toAiRunPayload({id:'test',providerId:1,metricId:103,question:'test'}).metricId,103)
console.log('PASS: UTF-8/CRLF chunks, frame content, sequence, terminal, size, safe errors, asset/legacy payloads')

assert.equal('useKnowledge' in toAiRunPayload({id:'x',providerId:1,question:'q',useKnowledge:false,useMemory:false}),false)
assert.equal(toAiRunPayload({id:'x',providerId:1,question:'q',useKnowledge:true}).useKnowledge,true)

assert.equal('useSharedKnowledge' in toAiRunPayload({id:'x',providerId:1,question:'q',useSharedKnowledge:false}),false)
assert.equal(toAiRunPayload({id:'x',providerId:1,question:'q',useSharedKnowledge:true}).useSharedKnowledge,true)

const spaceWire=toAiRunPayload({id:'space',providerId:1,question:'q',assetType:'personal',assetId:1,knowledgeSpaceId:'selected-space',useSharedKnowledge:true})
assert.equal(spaceWire.knowledgeSpaceId,'selected-space')
assert.equal(spaceWire.useSharedKnowledge,true)
assert.equal('knowledgeSpaceId' in wire,false)
console.log('PASS: explicit space payload preserved; legacy request does not enable space')
