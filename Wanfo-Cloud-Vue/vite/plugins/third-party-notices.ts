import fs from 'node:fs'
import path from 'node:path'
import crypto from 'node:crypto'
import type { Plugin } from 'vite'

type Notice = { source: string; file: string; sha256: string }
type Locked = { version?: string; name?: string; license?: string; integrity?: string }
type Supplement = { file: string; source: string; sha256: string; terms: string }

// Exact upstream versions for which the npm tarball omits the root license.
const supplements: Record<string, Supplement> = {
  '@antv/s2@2.7.2': {
    file: 'antv-s2-2.7.2-LICENSE.txt', terms: 'MIT',
    source: 'https://raw.githubusercontent.com/antvis/S2/1702f45f6b29275528b7601d44ba59967f397799/LICENSE',
    sha256: '29fc754dd8f9906bf45142832ecb871b965daf1c5fb5145b652068fadfe77795'
  },
  '@vueup/vue-quill@1.2.0': {
    file: 'vueup-vue-quill-1.2.0-LICENSE.txt', terms: 'MIT',
    source: 'https://raw.githubusercontent.com/vueup/vue-quill/f544b92bcf63de212a8f79637050d4577c7d6010/LICENSE',
    sha256: 'b61d0c6177b553900ac2da99c31b21bace6fb607f6db2a7d9172e2bc4ffb5d54'
  },
  'vue-cropper@1.1.1': {
    file: 'vue-cropper-1.1.1-LICENSE.txt', terms: 'MIT',
    source: 'https://raw.githubusercontent.com/xyxiao001/vue-cropper/bdbdd54e907cc8e6c719d6e4f6e1d9ccb9863f09/LICENSE',
    sha256: '55d69689c666452d42be082309846bfbd0bdb5253d415efc2240bf12333521e7'
  }
}

const declarations: Record<string, string> = {
  '@antv/event-emitter@0.1.3': 'https://github.com/antvis/event-emitter/blob/f46ff7712f332ef1c8b7601eb88b5784ad4edaa1/package.json',
  '@antv/g-lite@2.7.1': 'https://github.com/antvis/G/blob/35724e7971720d4bf9b56fbf1eddcf18c86384d5/packages/g-lite/package.json'
}

const sha256 = (bytes: Buffer | string) => crypto.createHash('sha256').update(bytes).digest('hex')
const json = (obj: unknown) => JSON.stringify(obj, null, 2) + '\n'

// Compare explicit headings only. Combined/custom grants require manual interpretation.
function namedTerms(text: string) {
  const head = text.trimStart().split(/\r?\n/,1)[0].trim()
  if (/^(?:The )?MIT License(?: \(MIT\))?$/i.test(head)) return 'MIT'
  if (/^BSD [23]-Clause License$/i.test(head)) return head.includes('3') ? 'BSD-3-Clause' : 'BSD-2-Clause'
  if (/^ISC License$/i.test(head)) return 'ISC'
}

function hasMitAttribution(text: string) {
  return text.split(/\r?\n/).some(line => {
    const owner = /^\s*(?:#+\s*)?(?:Copyright\b|©)\s*(?:\(c\)|©)?\s*(?:\d{4}(?:\s*[-–,]\s*(?:\d{4}|present))*[,\s]*)?(.+)$/i.exec(line)?.[1].trim()
    return !!owner && /\p{L}/u.test(owner) && !/(?:^the above |permission notice|[[<](?:year|yyyy|name|copyright holders?|full name|fullname)[\]>])/i.test(owner)
  })
}

function npmModule(id: string) {
  const parts = id.replaceAll('\\', '/').replace(/^\0/, '').split('?')[0].split('/')
  const first = parts.indexOf('node_modules')
  if (first < 0) return
  const last = parts.lastIndexOf('node_modules')
  const end = last + (parts[last + 1]?.startsWith('@') ? 3 : 2)
  return { module: parts.slice(first).join('/'), owner: parts.slice(first, end).join('/') }
}

export default function thirdPartyNotices(): Plugin {
  let root: string
  const prefix = 'third-party/frontend/'
  return {
    name: 'wanfo-frontend-notices',
    apply: 'build',
    enforce: 'post',
    configResolved(config) { root = config.root },
    generateBundle(_options, bundle) {
      const lockBytes = fs.readFileSync(path.join(root, 'package-lock.json'))
      const lock: Record<string, Locked> = JSON.parse(lockBytes.toString('utf8')).packages
      const owners = new Set<string>()
      function select(id: string) {
        const match = npmModule(id)
        if (!match) return
        if (!Object.hasOwn(lock, match.owner)) throw Error('Bundled package missing from npm lockfile: ' + match.owner)
        owners.add(match.owner)
        return match.module
      }
      const modules: Record<string, string[]> = {}
      for (const [filename, entry] of Object.entries(bundle)) {
        const ids = entry.type === 'chunk' ? Object.keys(entry.modules) : (entry.originalFileNames || [])
        modules[filename] = [...new Set(ids.map(select).filter((v): v is string => !!v))].sort()
      }
      // Vite can merge style-only chunks into CSS assets before generateBundle.
      const styles = [...this.getModuleIds()].filter(id => /\.(css|scss|less|styl)(\?|$)/i.test(id))
      const styleModules = [...new Set(styles.map(select).filter((v): v is string => !!v))].sort()
      // Rollup owns module membership; public files copied verbatim are audited separately.
      const originals = new Map<string, Buffer>()
      const rows = []
      for (const owner of [...owners].sort()) {
        const pkgDir = path.join(root,owner)
        const pkg = JSON.parse(fs.readFileSync(path.join(pkgDir,'package.json'), 'utf8'))
        const locked = lock[owner]
        const expected = locked.name || owner.split('node_modules/').at(-1)
        if (pkg.name !== expected || pkg.version !== locked.version) throw Error('Installed package differs from lock: ' + owner)
        const key = pkg.name + '@' + pkg.version
        const notices: Notice[] = []
        function add(source: string, bytes: Buffer) {
          const sha = sha256(bytes)
          originals.set(sha,bytes)
          notices.push({source, file:'originals/'+sha+'.txt', sha256:sha})
        }
        const files = fs.readdirSync(pkgDir, {withFileTypes:true}).filter(f=>f.isFile()).map(f=>f.name).sort()
        const licenses = files.filter(f=>/^(licen[cs]e|copying|notice|copyright)(?:$|[. _-])/i.test(f))
        let hasLicense = licenses.some(f=>/^(licen[cs]e|copying)/i.test(f))
        for (const f of licenses) add(owner+'/'+f,fs.readFileSync(path.join(pkgDir,f)))
        const supplement = supplements[key]
        if (!hasLicense && supplement) {
          const bytes = fs.readFileSync(path.join(root,'vite/notices',supplement.file))
          if (sha256(bytes) !== supplement.sha256) throw Error('Upstream notice changed: '+key)
          add(supplement.source, bytes)
          hasLicense = true
        }
        if (!hasLicense && key === 'fast-diff@1.2.0' && locked.license === 'Apache-2.0') {
          const body = fs.readFileSync(path.join(pkgDir,'diff.js'),'utf8')
          const header = body.match(/^\s*\/\*[\s\S]*?\*\//)?.[0]
          if (!header?.includes('Copyright 2006 Google Inc.') || !header.includes('Apache License, Version 2.0')) {
            throw Error('Unrecognized fast-diff license header')
          }
          const apache = fs.readFileSync(path.join(root,'node_modules/typescript/LICENSE.txt'))
          if (!apache.includes('Version 2.0, January 2004') || !apache.includes('END OF TERMS AND CONDITIONS')) {
            throw Error('Apache-2.0 license text missing')
          }
          add(owner+'/diff.js#original-header', Buffer.from(header))
          add('Apache-2.0 text (node_modules/typescript/LICENSE.txt)', apache)
          hasLicense = true
        }
        const licenseTexts = notices.filter(n => !/(?:^|\/)(?:NOTICE|COPYRIGHT)(?:$|[. _-])/i.test(n.source))
                                   .map(n => originals.get(n.sha256)!.toString('utf8'))
        const explicitTerms = [...new Set(licenseTexts.map(namedTerms).filter(Boolean))]
        const issues = []
        if (!hasLicense) issues.push('upstream-notice-needed')
        const declared = locked.license || pkg.license
        if (typeof declared === 'string' && /^(?:MIT|ISC|BSD-[23]-Clause|Apache-2\.0|0BSD)$/.test(declared)
            && explicitTerms.length === 1 && declared !== explicitTerms[0]) issues.push('declaration-and-upstream-terms-differ')
        if (hasLicense && declared === 'MIT' && !notices.some(n=>hasMitAttribution(originals.get(n.sha256)!.toString('utf8')))) {
          issues.push('copyright-attribution-needs-review')
        }
        if (typeof pkg.license === 'string' && locked.license && pkg.license !== locked.license) issues.push('lock-and-manifest-differ')
        rows.push({name:pkg.name, version:pkg.version, packagePath:owner, integrity:locked.integrity,
          license:declared || null, explicitUpstreamTerms:explicitTerms,
          declarationSource:declarations[key], notices, issues})
      }
      const emit = (name:string,source:string | Buffer) => this.emitFile({type:'asset',fileName:prefix+name,source})
      for (const [sha,bytes] of originals) emit('originals/'+sha+'.txt',bytes)
      const pending = rows.filter(r=>r.issues.length).map(r=>({package:r.name+'@'+r.version, issues:r.issues}))
      emit('rollup-modules.json',json({chunks:modules,styles:styleModules}))
      emit('notices-index.json',json(rows))
      emit('summary.json',json({packageLockSha256:sha256(lockBytes),packages:rows.length,uniqueTexts:originals.size,pending}))
      emit('README.txt','前端第三方软件通知\n\nnotices-index.json 按实际构建使用的 npm 包列出版本、声明、原文路径及摘要。许可原文位于 originals。summary.json 登记待核实事项。rollup-modules.json 记录构建输入。应用代码、地图和其他随附资料另见安装包说明。\n')
      if (pending.length) this.warn('Third-party notices require review: '+pending.map(r=>r.package).join(', '))
    }
  }
}
