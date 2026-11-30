import assert from 'node:assert/strict'
import fs from 'node:fs/promises'
import os from 'node:os'
import path from 'node:path'
import { test } from 'node:test'
import { build } from 'vite'
import thirdPartyNotices from '../vite/plugins/third-party-notices.ts'

async function fixture(t, {name='example-notices', version='1.0.0', lockVersion=version, license='MIT', text}) {
  const root = await fs.mkdtemp(path.join(os.tmpdir(), 'wanfo-notice-test-'))
  t.after(() => fs.rm(root, {recursive:true, force:true}))
  const pkg = path.join(root,'node_modules',name)
  await fs.mkdir(pkg,{recursive:true})
  await fs.writeFile(path.join(pkg,'index.js'), 'export default 7')
  await fs.writeFile(path.join(pkg,'package.json'), JSON.stringify({name,version,license,type:'module',main:'index.js'}))
  if (text) await fs.writeFile(path.join(pkg,'LICENSE'),text)
  const lock = {packages:{['node_modules/'+name]:{version:lockVersion,license}}}
  await fs.writeFile(path.join(root,'package-lock.json'),JSON.stringify(lock))
  await fs.writeFile(path.join(root,'index.js'), 'import value from '+JSON.stringify(name)+';console.log(value)')
  return {
    root,
    async run() {
      await build({root,configFile:false,logLevel:'silent',plugins:[thirdPartyNotices()],
        build:{minify:false,rollupOptions:{input:path.join(root,'index.js')}}})
      return JSON.parse(await fs.readFile(path.join(root,'dist/third-party/frontend/summary.json'),'utf8'))
    }
  }
}

test('a declared MIT license without a notice remains pending',async t=>{
  const summary=await (await fixture(t,{})).run()
  assert.deepEqual(summary.pending[0].issues,['upstream-notice-needed'])
})

test('unfilled MIT copyright holders are flagged and the supplied text is retained',async t=>{
  const summary=await (await fixture(t,{text:'MIT License\nCopyright (c) [year] [fullname]\n'})).run()
  assert.equal(summary.uniqueTexts,1)
  assert.deepEqual(summary.pending[0].issues,['copyright-attribution-needs-review'])
})

test('declared MIT and a bundled BSD license produce a review item',async t=>{
  const summary=await (await fixture(t,{text:'BSD 3-Clause License\nCopyright (c) 2022 Example Contributors'})).run()
  assert.deepEqual(summary.pending[0].issues,['declaration-and-upstream-terms-differ'])
})

test('version mismatch stops the build',async t=>{
  await assert.rejects((await fixture(t,{lockVersion:'1.0.1'})).run(),/differs from lock/)
})

test('modified pinned upstream notice stops the build',async t=>{
  const f=await fixture(t,{name:'@antv/s2',version:'2.7.2'})
  await fs.mkdir(path.join(f.root,'vite/notices'),{recursive:true})
  await fs.writeFile(path.join(f.root,'vite/notices/antv-s2-2.7.2-LICENSE.txt'),'Changed text')
  await assert.rejects(f.run(),/Upstream notice changed/)
})
