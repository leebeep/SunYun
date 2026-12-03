import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const fe = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..')
const src = path.resolve(fe, '../docs/manual')
const dst = path.join(fe, 'public/manual')

fs.mkdirSync(dst, { recursive: true })
fs.copyFileSync(path.join(src, '企业-系统使用SOP.md'), path.join(dst, 'SOP.md'))
fs.rmSync(path.join(dst, 'images'), { recursive: true, force: true })
fs.cpSync(path.join(src, 'images'), path.join(dst, 'images'), { recursive: true })

const n = fs.readdirSync(path.join(dst, 'images')).length
console.log(`[sync-manual] SOP.md + ${n} images -> public/manual/`)
