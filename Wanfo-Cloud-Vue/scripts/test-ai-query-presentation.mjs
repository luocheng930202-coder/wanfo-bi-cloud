import fs from 'node:fs'
import ts from 'typescript'
import assert from 'node:assert/strict'
const js=ts.transpileModule(fs.readFileSync(new URL('../src/utils/aiQueryPresentation.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText
const {chartRows,snapshotCsv,comparisonBars,queryColumnLabels}=await import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'))
const snapshot={columns:['group_value','measure_value'],rows:[{group_value:'=HYPERLINK("evil")',measure_value:2},{group_value:'negative',measure_value:-1},{group_value:null,measure_value:0}]}
const bars=chartRows(snapshot);assert.equal(bars.length,3);assert.equal(bars[0].width,50);assert.equal(bars[1].left,25);assert.equal(bars[2].width,0)
assert.equal(chartRows({...snapshot,rows:[{group_value:'large',measure_value:Number.MAX_SAFE_INTEGER+1}]}).length,0)
assert.equal(chartRows({...snapshot,rows:[{group_value:'null',measure_value:null}]}).length,0)
assert.equal(chartRows({...snapshot,rows:[{group_value:'bad',measure_value:Infinity}]}).length,0)
const csv=snapshotCsv(snapshot);assert.ok(csv.startsWith('\uFEFF'));assert.ok(csv.includes('"\'=HYPERLINK(""evil"")"'));assert.ok(csv.includes('"negative","-1"'))
assert.ok(snapshotCsv({...snapshot,rows:[{group_value:'\t=1',measure_value:2}]}).includes("'\t=1"))
assert.ok(snapshotCsv({...snapshot,rows:[{group_value:'a\nb',measure_value:2}]}).includes('"a\nb"'))
console.log('PASS: same-snapshot signed bars, unsafe numeric fallback, CSV quoting/formula protection')

assert.ok(snapshotCsv({...snapshot,rows:[{group_value:'\u0000=1',measure_value:2}]}).includes("'\u0000=1"))
assert.ok(snapshotCsv({...snapshot,rows:[{group_value:'\u200b=1',measure_value:2}]}).includes("'\u200b=1"))

const planJs=ts.transpileModule(fs.readFileSync(new URL('../src/utils/aiQueryPlan.ts',import.meta.url),'utf8'),{compilerOptions:{module:ts.ModuleKind.ESNext}}).outputText
const {assertQueryFiltersEcho,assertQueryOrderingEcho}=await import('data:text/javascript;base64,'+Buffer.from(planJs).toString('base64'))
const filter={field:'school',operator:'EQ',value:'A'}
assert.doesNotThrow(()=>assertQueryFiltersEcho([],undefined))
assert.doesNotThrow(()=>assertQueryFiltersEcho([filter],[filter]))
assert.throws(()=>assertQueryFiltersEcho([filter],undefined))
assert.throws(()=>assertQueryFiltersEcho([],[filter]))
assert.throws(()=>assertQueryFiltersEcho([filter],[{...filter,value:'B'}]))
assert.doesNotThrow(()=>assertQueryFiltersEcho([{field:'school',operator:'IS_NULL',value:''}],[{field:'school',operator:'IS_NULL',value:null}]))
console.log('PASS: legacy dropped filters, unexpected filters and changed values cannot execute')

assert.doesNotThrow(()=>assertQueryOrderingEcho('',100,undefined,100))
assert.doesNotThrow(()=>assertQueryOrderingEcho('DESC',2,'DESC',2))
assert.throws(()=>assertQueryOrderingEcho('DESC',2,undefined,2))
assert.throws(()=>assertQueryOrderingEcho('DESC',2,'ASC',2))
assert.throws(()=>assertQueryOrderingEcho('DESC',2,'DESC',100))
console.log('PASS: ranking cannot execute with legacy dropped order, changed direction or ignored limit')

const comparison={kind:'comparison',columns:['current_value','previous_value','change_value','change_percent'],rows:[{current_value:'150.50',previous_value:'-100.25',change_value:'250.75',change_percent:null}]}
assert.equal(comparisonBars(comparison).length,2)
assert.equal(comparisonBars(comparison)[0].value,150.5)
assert.equal(comparisonBars(comparison)[1].left<50,true)
for(const value of [null,'NaN','1e20','9007199254740993.12','1000000000000000.01',Infinity])assert.equal(comparisonBars({...comparison,rows:[{current_value:value,previous_value:'1'}]}).length,0)
assert.equal(comparisonBars({...comparison,rows:[{current_value:'0',previous_value:'0'}]})[0].width,0)
assert.equal(queryColumnLabels.change_percent,'变化率（%）')
assert.ok(snapshotCsv(comparison).includes('150.50'))
assert.ok(snapshotCsv({...comparison,rows:[{current_value:'9007199254740993.12'}]}).includes('9007199254740993.12'))
console.log('PASS: two-period bars share returned values; decimal precision fallback, nulls, labels and CSV preserved')
const grouped={...comparison,comparison:{mode:'grouped'},columns:['group_value',...comparison.columns],rows:[{group_value:'A',current_value:'150',previous_value:'100',change_value:'50',change_percent:'50.000000'},{group_value:'B',current_value:'-20',previous_value:'10',change_value:'-30',change_percent:'-300.000000'}]}
assert.deepEqual(comparisonBars(grouped).map(bar=>bar.label),['A · 本期','A · 对照期','B · 本期','B · 对照期'])
assert.equal(comparisonBars(grouped)[2].left<50,true)
assert.equal(comparisonBars({...grouped,limitReached:true}).length,0)
assert.equal(comparisonBars({...grouped,rows:Array(21).fill(grouped.rows[0])}).length,0)
assert.equal(comparisonBars({...grouped,rows:[{group_value:'new',current_value:'1',previous_value:null}]}).length,0)
assert.equal(comparisonBars({...grouped,rows:[{group_value:'large',current_value:'9007199254740993.12',previous_value:'1'}]}).length,0)
assert.ok(snapshotCsv(grouped).includes('"A","150","100","50","50.000000"'))
assert.ok(snapshotCsv({...grouped,rows:[{group_value:'=1',current_value:'1',previous_value:null}]}).includes('"\'=1","1",""'))
console.log('PASS: complete grouped comparison bars, bounds, missing-period and precision fallback, CSV aligned values')

const multiSnapshot={columns:['group_1','group_2','measure_1','measure_2'],columnLabels:{group_1:'channel',group_2:'province',measure_1:'SUM amount',measure_2:'COUNT amount'},rows:[{group_1:'A',group_2:'P',measure_1:30,measure_2:2}],limitReached:false,reference:'/asset',notice:'checked'}
assert.deepEqual(chartRows(multiSnapshot),[])
assert.ok(snapshotCsv(multiSnapshot).includes('"SUM amount","COUNT amount"'))
assert.ok(snapshotCsv(multiSnapshot).includes('"A","P","30","2"'))
console.log('PASS: multi-measure table CSV retains column meanings without merging measures into bars')

const aliased={...snapshot,columns:['group_1','measure_1'],rows:[{group_1:'育才中学',measure_1:12480},{group_1:'第一实验学校',measure_1:8620}]}
assert.deepEqual(chartRows(aliased).map(b=>[b.label,b.value]),[['育才中学',12480],['第一实验学校',8620]])
assert.equal(chartRows(aliased)[0].width,50)
for(const value of [null,'12480',Infinity,Number.MAX_SAFE_INTEGER+1])assert.deepEqual(chartRows({...aliased,rows:[{group_1:'A',measure_1:value}]}),[])
assert.deepEqual(chartRows({...aliased,columns:['group_1','measure_1','measure_2']}),[])
console.log('PASS: aliased single-dimension single-measure queries draw exact returned values, unsafe or mixed measures stay table-only')
