import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import ts from 'typescript'
import {test} from 'node:test'
const moduleUrl=code=>'data:text/javascript;base64,'+Buffer.from(code).toString('base64')
async function load(file){const code=ts.transpileModule(await fs.readFile(file,'utf8'),{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ES2022}}).outputText;return import(moduleUrl(code))}
const {builtinMaterials}=await load(new URL('../src/utils/biBuiltinMaterials.ts',import.meta.url))
const {validateImageDataUrl}=await load(new URL('../src/utils/biImageDataUrl.ts',import.meta.url))
const {normalizeDashboard}=await load(new URL('../src/utils/biPresentation.ts',import.meta.url))
test('stable material IDs, insert dimensions and safe original SVG payloads',()=>{
 assert.deepEqual(builtinMaterials.map(m=>m.id),[...Array.from({length:9},(_,i)=>`board-${i+1}`),'shape-rect','shape-circle','shape-triangle'])
 for(const m of builtinMaterials){assert.equal(validateImageDataUrl(m.image),m.image);const svg=Buffer.from(m.image.split(',')[1],'base64').toString();assert.match(svg,/Original Wanfo geometric artwork/);assert.match(svg,/SPDX-License-Identifier: MIT/);assert.doesNotMatch(svg,/<!DOCTYPE|<script|foreignObject|\bon\w+=|\bhref=|p-id=/i);assert.equal(m.category,m.id.startsWith('board')?'board':'shape');assert.ok(m.w>=180&&m.h>=160)}
})
const legacyPath=process.env.WANFO_MATERIAL_LEGACY_LIBRARY
test('actual legacy embedded images remain readable and round-trip without migration',{skip:!legacyPath},async()=>{
 const legacy=(await load(legacyPath)).builtinMaterials
 assert.deepEqual(builtinMaterials.map(({image,...m})=>m),legacy.map(({image,...m})=>m))
 const panels=legacy.map((m,i)=>({key:m.id,title:m.label,componentType:'image',x:30+(i%3)*450,y:30+Math.floor(i/3)*300,w:m.w,h:m.h,locked:i%3===0,hidden:false,style:{showTitle:false,opacity:70},content:{image:validateImageDataUrl(m.image)}}))
 const document={schemaVersion:1,kind:'screen',layout:'absolute',scene:{width:1920,height:1440,fit:'contain'},name:'Legacy compatibility',panels}
 const restored=normalizeDashboard(JSON.parse(JSON.stringify(normalizeDashboard(document))))
 for(const [i,panel] of restored.panels.entries()){assert.deepEqual(panel.content,panels[i].content);for(const key of ['key','x','y','w','h','locked','hidden'])assert.equal(panel[key],panels[i][key]);assert.notEqual(panel.content.image,builtinMaterials[i].image)}
})
