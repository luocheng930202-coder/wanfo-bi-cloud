import fs from 'node:fs'
import path from 'node:path'
import {fileURLToPath} from 'node:url'
import {spawnSync} from 'node:child_process'
const project=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..')
const input=process.argv[2] || process.env.WANFO_ENTERPRISE_FRONTEND_ROOT
if(!input)throw Error('Provide the separate enterprise frontend directory')
const privateRoot=fs.realpathSync(input)
if(!fs.existsSync(path.join(privateRoot,'index.ts')))throw Error('Enterprise entry missing')
// Vue's type generator must resolve the same installed Vue package as the community project.
const config=path.join(project,'.local-enterprise-typecheck.json')
if(fs.existsSync(config) && !JSON.parse(fs.readFileSync(config,'utf8')).wanfoGeneratedEditionConfig)throw Error('Refusing to replace an unrelated local config')
const slash=value=>value.replaceAll('\\','/')
fs.writeFileSync(config,JSON.stringify({extends:'./tsconfig.json',wanfoGeneratedEditionConfig:true,compilerOptions:{paths:{'vue':['node_modules/vue'],'element-plus':['node_modules/element-plus'],'@/*':['src/*'],'@wanfo/enterprise':[slash(path.relative(project,path.join(privateRoot,'index.ts')))]}},include:['src/**/*.ts','src/**/*.vue','vite/**/*.ts','auto-imports.d.ts','vite.config.ts',slash(path.join(privateRoot,'*.ts')),slash(path.join(privateRoot,'*.vue'))]},null,2))
const result=spawnSync(process.execPath,[path.join(project,'node_modules/vue-tsc/bin/vue-tsc.js'),'--noEmit','--pretty','false','--project',config],{cwd:project,stdio:'inherit'})
process.exit(result.status ?? 1)
