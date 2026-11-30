import fs from 'node:fs/promises'
import assert from 'node:assert/strict'
import {test} from 'node:test'
import ts from 'typescript'
const source=await fs.readFile(new URL('../src/utils/biDashboardNavigation.ts',import.meta.url),'utf8')
const js=ts.transpileModule(source,{compilerOptions:{target:ts.ScriptTarget.ES2022,module:ts.ModuleKind.ES2022}}).outputText
const {navigationTarget,parseRegionTargets}=await import('data:text/javascript;base64,'+Buffer.from(js).toString('base64'))
test('county targets stay explicit and cannot supply URLs, filters or unsafe IDs',()=>{
 const config={regions:parseRegionTargets('430121=265\n430102=266'),home:264}
 assert.equal(navigationTarget(config,'430121'),265)
 assert.equal(navigationTarget(config),264)
 assert.equal(navigationTarget(config,'430103'),undefined)
 assert.equal(navigationTarget(config,'https://example.com'),undefined)
 assert.equal(navigationTarget({home:Number.MAX_SAFE_INTEGER+1}),undefined)
 for(const value of ['430121=https://example.com','430121=1\n430121=2','430121=-1','430121=1?x=2'])assert.throws(()=>parseRegionTargets(value))
})
