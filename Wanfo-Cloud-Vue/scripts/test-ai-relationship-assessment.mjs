import fs from 'node:fs'
import ts from 'typescript'
import assert from 'node:assert/strict'
const code=ts.transpileModule(fs.readFileSync(new URL('../src/utils/aiRelationshipAssessment.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText
const {parseAiRelationshipAssessment:parse}=await import('data:text/javascript;base64,'+Buffer.from(code).toString('base64'))
const raw={status:'REGISTERED_JOINS',registeredJoinCount:1,joins:[{step:1,joinType:'LEFT',visibleFields:['r_province'],cardinality:'UNVERIFIED',rightTable:'private_table'}],cardinalityVerified:false,grainVerified:false,automaticExpansionAllowed:false,notice:'风险尚未认证',boundary:'不新增关联',sql:'SELECT private'}
const out=parse(raw);assert.ok(!JSON.stringify(out).includes('private'));assert.deepEqual(out.joins[0].visibleFields,['r_province']);out.joins[0].visibleFields.push('changed');assert.equal(raw.joins[0].visibleFields.length,1)
for(const patch of [{cardinalityVerified:true},{grainVerified:true},{automaticExpansionAllowed:true},{registeredJoinCount:2},{joins:[{...raw.joins[0],joinType:'CROSS'}]},{joins:[{...raw.joins[0],step:2}]}])assert.throws(()=>parse({...raw,...patch}))
assert.equal(parse(undefined),undefined)
console.log('PASS: bounded unverified relationship projection, no raw SQL/table fields, invalid certification/step/type rejected')
