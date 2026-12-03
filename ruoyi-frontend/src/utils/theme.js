// 处理主题样式（2026-12-01 评审 R1/R2 重构）
// 主色拆「填充 / 文字」两个用途：
//  - 填充（--el-color-primary 基值 + --br-primary）：实心按钮、开关、选中块等「色块」，
//    明暗同值——暗底上保持品牌蓝底白字（白字 5.17:1），不再整体压暗；
//  - 文字（--br-primary-text）：链接、文字按钮、状态 tag 文字等「暗底上的小字」，
//    明色与基值同值；暗色向白逐档提亮至暗底 ≥4.5:1。
//    填充与文字对亮度的要求互斥（白字要底暗、暗底要字亮），单一变量无法两全。
// light-N / dark-N 的混色方向跟随 EP 官方暗色约定（html.dark 内 light-9 是暗色块、
// dark-2 是浅蓝）：明色 light-N 向白混；暗色 light-N 向暗底混、dark-N 向白混。
// 否则暗色 light-9 会被算成近白色，盖掉 dark/css-vars.css 的官方暗色值（R2 白块根因）。
export function handleThemeStyle(theme) {
  const root = document.documentElement
  const isDark = root.classList.contains('dark')

  root.style.setProperty('--el-color-primary', theme)
  root.style.setProperty('--br-primary', theme)
  root.style.setProperty('--br-primary-text', isDark ? primaryTextForDark(theme) : theme)
  for (let i = 1; i <= 9; i++) {
    root.style.setProperty(`--el-color-primary-light-${i}`, isDark ? mixHexColors(theme, '#141414', i / 10) : `${getLightColor(theme, i / 10)}`)
  }
  for (let i = 1; i <= 9; i++) {
    root.style.setProperty(`--el-color-primary-dark-${i}`, isDark ? mixHexColors(theme, '#ffffff', i / 10) : `${getDarkColor(theme, i / 10)}`)
  }
}

/** 暗色下主色作文字/描边：向白逐档提亮，直至在 EP 暗底（#141414）上 ≥4.5:1；上限 80% 防洗成白 */
export function primaryTextForDark(theme) {
  for (let t = 0.3; t <= 0.8; t += 0.1) {
    const mixed = mixHexColors(theme, '#ffffff', t)
    if (contrastRatio(mixed, '#141414') >= 4.5) return mixed
  }
  return mixHexColors(theme, '#ffffff', 0.8)
}

/** WCAG 相对亮度 */
function relativeLuminance(hex) {
  const [r, g, b] = hexToRgb(hex).map((c) => {
    c /= 255
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)
  })
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** WCAG 对比度（与 docs/design 审计脚本同口径） */
export function contrastRatio(fg, bg) {
  const l1 = relativeLuminance(fg)
  const l2 = relativeLuminance(bg)
  return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05)
}

/** 混合两种十六进制颜色 */
export function mixHexColors(fg, bg, t) {
  const a = hexToRgb(String(fg).replace('#', ''))
  const b = hexToRgb(String(bg).replace('#', ''))
  const out = [0, 1, 2].map((i) => Math.round(a[i] * (1 - t) + b[i] * t))
  return rgbToHex(out[0], out[1], out[2])
}

// hex颜色转rgb颜色
export function hexToRgb(str) {
  str = str.replace('#', '')
  let hexs = str.match(/../g)
  for (let i = 0; i < 3; i++) {
    hexs[i] = parseInt(hexs[i], 16)
  }
  return hexs
}

// rgb颜色转Hex颜色
export function rgbToHex(r, g, b) {
  let hexs = [r.toString(16), g.toString(16), b.toString(16)]
  for (let i = 0; i < 3; i++) {
    if (hexs[i].length == 1) {
      hexs[i] = `0${hexs[i]}`
    }
  }
  return `#${hexs.join('')}`
}

// 变浅颜色值
export function getLightColor(color, level) {
  let rgb = hexToRgb(color)
  for (let i = 0; i < 3; i++) {
    rgb[i] = Math.floor((255 - rgb[i]) * level + rgb[i])
  }
  return rgbToHex(rgb[0], rgb[1], rgb[2])
}

// 变深颜色值
export function getDarkColor(color, level) {
  let rgb = hexToRgb(color)
  for (let i = 0; i < 3; i++) {
    rgb[i] = Math.floor(rgb[i] * (1 - level))
  }
  return rgbToHex(rgb[0], rgb[1], rgb[2])
}
