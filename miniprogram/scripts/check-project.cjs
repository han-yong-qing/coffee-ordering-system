// 静态项目校验；不替代微信开发者工具编译和真机测试。
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const root = path.resolve(__dirname, '..')
let files = 0
function walk(dir) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    if (['node_modules', 'miniprogram_npm', 'scripts'].includes(entry.name)) continue
    const full = path.join(dir, entry.name)
    if (entry.isDirectory()) walk(full)
    else if (entry.name.endsWith('.json')) { JSON.parse(fs.readFileSync(full, 'utf8')); files++ }
    else if (entry.name.endsWith('.js')) { new vm.Script(fs.readFileSync(full, 'utf8'), { filename: full }); files++ }
  }
}
walk(root)
const app = JSON.parse(fs.readFileSync(path.join(root, 'app.json'), 'utf8'))
for (const page of app.pages) for (const ext of ['.js', '.json', '.wxml']) {
  if (!fs.existsSync(path.join(root, page + ext))) throw new Error(`缺少页面文件: ${page}${ext}`)
}
for (const page of app.pages) {
const components = JSON.parse(fs.readFileSync(path.join(root, page + '.json'), 'utf8')).usingComponents || {}
for (const component of Object.values(components)) {
  const parts = component.split('/')
  const packageName = parts.slice(0, 2).join('/')
  const packageRoot = path.join(root, 'node_modules', packageName)
  const info = JSON.parse(fs.readFileSync(path.join(packageRoot, 'package.json'), 'utf8'))
  const filename = path.join(packageRoot, info.miniprogram || '', ...parts.slice(2)) + '.json'
  if (!fs.existsSync(filename)) throw new Error(`缺少 npm 组件: ${component}，请先 npm ci`)
}
}
console.log(`静态校验通过：${files} 个 JS/JSON，${app.pages.length} 个页面；尚需开发者工具构建 npm 与编译。`)
