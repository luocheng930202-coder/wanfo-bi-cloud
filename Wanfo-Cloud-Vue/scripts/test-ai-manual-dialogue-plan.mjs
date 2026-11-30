import fs from 'node:fs'
import ts from 'typescript'
import assert from 'node:assert/strict'
const relationCode=ts.transpileModule(fs.readFileSync(new URL('../src/utils/aiRelationshipAssessment.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText
const relationUrl='data:text/javascript;base64,'+Buffer.from(relationCode).toString('base64')
const code=ts.transpileModule(fs.readFileSync(new URL('../src/utils/aiManualDialoguePlan.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText.replace("'./aiRelationshipAssessment'",JSON.stringify(relationUrl))
const {manualDialoguePlan,dialogueNeedsModel}=await import('data:text/javascript;base64,'+Buffer.from(code).toString('base64'))
const raw={status:'validated',ticket:'actor-bound-ticket',datasetId:158,dimension:'channel',measure:'amount',aggregation:'SUM',limit:10,sortOrder:'DESC',filters:[{field:'order_date',operator:'GTE',value:'2026-01-01'}],notice:'checked'}
const p=manualDialoguePlan(raw)
assert.equal(p.ticket,raw.ticket);assert.equal(p.assetId,158);assert.equal(p.assetType,'dataset');assert.equal(p.limit,10);assert.equal(p.sortOrder,'DESC');assert.deepEqual(p.filters,raw.filters);assert.ok(p.notice.includes('确认后才取数'))
p.filters[0].value='changed';assert.equal(raw.filters[0].value,'2026-01-01')
for(const patch of [{status:'plan'},{ticket:''},{datasetId:'158'},{datasetId:Number.MAX_SAFE_INTEGER+1},{metricId:103},{dimension:undefined},{sortOrder:undefined},{sortOrder:'DESC;DROP'},{limit:101},{limit:1.5},{filters:undefined},{filters:[{field:'x',operator:'SQL',value:'bad'}]},{filters:[{field:'x',operator:'EQ',value:'a',sql:'bad'}]},{filters:[{field:'x',operator:'EQ',value:null}]}])assert.throws(()=>manualDialoguePlan({...raw,...patch}))
assert.doesNotThrow(()=>manualDialoguePlan({...raw,dimension:'',sortOrder:'',filters:[{field:'x',operator:'IS_NULL',value:null}]}))
assert.equal(dialogueNeedsModel('refine'),false)
for(const intent of ['auto','query','explain','unknown',''])assert.equal(dialogueNeedsModel(intent),true)
console.log('PASS: complete manual preview, independent filters, no metric fallback, malformed echoes rejected, explicit model-free refinement')

const multi={...raw,dimension:'',measure:'',aggregation:'',dimensions:['channel','province'],measures:[{field:'amount',aggregation:'SUM'},{field:'amount',aggregation:'COUNT'}]}
const mp=manualDialoguePlan(multi);assert.deepEqual(mp.dimensions,multi.dimensions);assert.deepEqual(mp.measures,multi.measures)
mp.measures[0].field='changed';assert.equal(multi.measures[0].field,'amount')
for(const patch of [{measure:'amount'},{dimensions:['channel','channel']},{measures:[]},{measures:[{field:'amount',aggregation:'SUM',alias:'unsafe'}]},{measures:[{field:'amount',aggregation:'SQL'}]},{measures:[multi.measures[0],multi.measures[0]]}])assert.throws(()=>manualDialoguePlan({...multi,...patch}))
console.log('PASS: multi-dimensional manual preview preserves all measures and rejects mixed/duplicate/arbitrary plans')

const ordered=manualDialoguePlan({...multi,sortMeasureIndex:1});assert.equal(ordered.sortMeasureIndex,1)
for(const index of [-1,2,1.5,'1'])assert.throws(()=>manualDialoguePlan({...multi,sortMeasureIndex:index}))
assert.throws(()=>manualDialoguePlan({...multi,sortOrder:'',sortMeasureIndex:1}))
assert.equal(manualDialoguePlan(raw).sortMeasureIndex,0)
console.log('PASS: selected sort measure preserved, legacy first-measure default and invalid echoes rejected')

const metric=manualDialoguePlan({...raw,metricId:103,publishedVersion:2,sortOrder:''});assert.equal(metric.assetType,'metric');assert.equal(metric.assetId,103);assert.equal(metric.publishedVersion,2);assert.throws(()=>manualDialoguePlan({...raw,metricId:103,publishedVersion:2}));
