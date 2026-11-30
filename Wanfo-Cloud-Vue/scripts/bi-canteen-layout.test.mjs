import fs from 'node:fs/promises'
import ts from 'typescript'
import assert from 'node:assert/strict'
import {test} from 'node:test'
const url=code=>'data:text/javascript;base64,'+Buffer.from(code).toString('base64')
const compile=async name=>ts.transpileModule(await fs.readFile(new URL('../src/utils/'+name+'.ts',import.meta.url),'utf8'),{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ES2022}}).outputText
const imageData=url(await compile('biImageDataUrl')),chartTypes=url(await compile('biChartTypes'))
const resolve=code=>code.replaceAll("'@/utils/biChartTypes'",JSON.stringify(chartTypes)).replaceAll("'./biChartTypes'",JSON.stringify(chartTypes))
const presentation=url(resolve(await compile('biPresentation'))),templates=url(resolve(await compile('biTemplates')))
const {parseLayoutTemplate,applyImportedTemplateLayout}=await import(url(resolve(await compile('biTemplateFiles')).replace("'./biPresentation'",JSON.stringify(presentation)).replace("'./biTemplates'",JSON.stringify(templates)).replace("'./biImageDataUrl'",JSON.stringify(imageData))))
for(const area of ['长沙市级','长沙县级'])test(area+' native template parses, retains editable components and starts without bindings',async()=>{
  const raw=await fs.readFile(new URL('../../doc/业务场景测试/多校区食堂/长沙两级大屏/'+area+'大屏_可编辑布局.bi-screen.json',import.meta.url),'utf8')
  const file=parseLayoutTemplate(raw),draft=applyImportedTemplateLayout(file,file.name)
  assert.equal(draft.scene.width,1920);assert.equal(draft.scene.height,1080)
  assert.equal(draft.panels.filter(p=>p.componentType==='kpi').length,6)
  assert.equal(draft.panels.filter(p=>p.componentType==='scene3d').length,1)
  assert.ok(draft.panels.every(p=>!p.chartId));assert.equal(draft.interaction.controls.length,0)
  assert.ok(!raw.includes('861.76'));assert.ok(!raw.includes('82.05'))
})
