import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import {existsSync} from 'node:fs'
import ts from 'typescript'
import {test} from 'node:test'
const opts={compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ES2022}}
const data=await fs.readFile(new URL('../src/utils/biSceneData.ts',import.meta.url),'utf8')
const map=(await fs.readFile(new URL('../src/utils/biSceneMap.ts',import.meta.url),'utf8')).replace(/^import .*$/gm,'')
const points=await fs.readFile(new URL('../src/utils/biSceneMapPoints.ts',import.meta.url),'utf8')
const code=[data,map,points].map(s=>ts.transpileModule(s,opts).outputText).join('\n')
const {prepareSceneMap,sceneSchoolPoints:parse,projectSchoolPoints:project}=await import('data:text/javascript;base64,'+Buffer.from(code).toString('base64'))
const row=(id='S1',extra={})=>({point_id:id,point_label:'虚构学校',point_region:'430121',point_longitude:105,point_latitude:25,point_value:0,...extra})
const geo={type:'FeatureCollection',features:[{properties:{adcode:'430121',name:'测试区县'},geometry:{type:'Polygon',coordinates:[[[100,20],[110,20],[110,30],[100,30],[100,20]],[[101,21],[102,21],[102,22],[101,22],[101,21]]]}}]}
test('point and boundary use the same projection; holes and outside points are rejected',()=>{
  const r=prepareSceneMap(geo)
  const parsed=parse([row(),row('hole',{point_longitude:101.5,point_latitude:21.5}),row('outside',{point_longitude:115})])
  const result=project(parsed.points,r)
  assert.equal(result.points.length,1);assert.deepEqual(result.points[0].position,[0,0]);assert.equal(result.points[0].value,0);assert.equal(result.outside,2)
})
test('no coordinate coercion to origin, duplicate IDs, mixed counties or silent truncation',()=>{
  assert.equal(parse([row('bad',{point_longitude:null})]).points.length,0)
  assert.equal(parse([row(),row()]).points.length,0)
  assert.equal(parse([row(),row('S2',{point_region:'430102'})]).scope,undefined)
  assert.equal(parse(Array.from({length:1001},(_,i)=>row('S'+i))).points.length,0)
})
test('empty and revoked payloads retain no points; only explicit detail fields are exposed',()=>{
  assert.equal(parse([]).points.length,0)
  const point=parse([row('S1',{point_purchase_yuan:100,point_period:'2026-11',secret:'not a detail field'})]).points[0]
  assert.deepEqual(point.details,[{label:'采购金额（元）',value:'100'},{label:'统计期间',value:'2026-11'}])
})
const dir=new URL('../../doc/业务场景测试/多校区食堂/长沙两级大屏/',import.meta.url)
const countyBoundaries=new URL('长沙市区县边界_内置版本.geojson',dir)
test('all 180 generated school coordinates stay in their own real county polygons',{skip: !existsSync(countyBoundaries)},async()=>{
  const raw=JSON.parse(await fs.readFile(countyBoundaries,'utf8'))
  const lines=(await fs.readFile(new URL('学校点位维表_全部虚构.csv',dir),'utf8')).trim().replace(/^\uFEFF/,'').split(/\r?\n/)
  const keys=lines.shift().split(',');const schools=lines.map(s=>Object.fromEntries(s.split(',').map((v,i)=>[keys[i],v])))
  const regions=prepareSceneMap(raw)
  for(const region of regions){
    const p=parse(schools.filter(s=>s.district_code===region.code).map(s=>row(s.school_id,{point_label:s.school_name,point_region:s.district_code,point_longitude:s.longitude,point_latitude:s.latitude})))
    assert.equal(p.points.length,20);assert.equal(project(p.points,regions).outside,0)
  }
})
