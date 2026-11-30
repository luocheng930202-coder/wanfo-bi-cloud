import fs from 'node:fs'
import ts from 'typescript'
import assert from 'node:assert/strict'
import test from 'node:test'
const js=ts.transpileModule(fs.readFileSync(new URL('../src/utils/shareExpiry.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText
const {shareExpiry}=await import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'))
test('short-lived links send only minutes, preserving exact approved lifetime',()=>{
 assert.deepEqual(shareExpiry('minutes',30),{expireMinutes:30})
 assert.deepEqual(shareExpiry('minutes',1),{expireMinutes:1})
 assert.deepEqual(shareExpiry('minutes',1440),{expireMinutes:1440})
 assert.deepEqual(shareExpiry('days',0),{expireDays:0})
 assert.deepEqual(shareExpiry('days',365),{expireDays:365})
})
test('cleared, fractional and invalid duration cannot silently create unlimited access',()=>{
 for(const value of [undefined,null,'30',NaN,Infinity,0,-1,1.5,1441])assert.throws(()=>shareExpiry('minutes',value))
 for(const value of [undefined,null,-1,366,.5])assert.throws(()=>shareExpiry('days',value))
 assert.throws(()=>shareExpiry('seconds',30))
})
