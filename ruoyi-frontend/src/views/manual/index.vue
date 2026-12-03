<template>
  <div class="manual">
    <header class="manual-header">
      <div class="manual-brand">
        <img src="@/assets/logo/logo.png" alt="logo" />
        <span>隼云ERP · 操作手册</span>
      </div>
      <a class="manual-back" href="/index">返回系统</a>
    </header>
    <div class="manual-body">
      <aside class="manual-toc" v-if="toc.length">
        <a
          v-for="t in toc"
          :key="t.id"
          :class="['toc-item', 'toc-' + t.level, { active: t.id === activeId }]"
          @click="scrollTo(t.id)"
        >{{ t.text }}</a>
      </aside>
      <main class="manual-main" v-loading="loading">
        <p v-if="error" class="manual-error">{{ error }}</p>
        <div v-else ref="articleRef" class="markdown-body" v-html="html"></div>
      </main>
    </div>
  </div>
</template>

<script setup>
import { marked } from 'marked'

const html = ref('')
const toc = ref([])
const activeId = ref('')
const loading = ref(true)
const error = ref('')
const articleRef = ref(null)

onMounted(async () => {
  try {
    const res = await fetch('/manual/SOP.md', { cache: 'no-cache' })
    if (!res.ok) throw new Error('HTTP ' + res.status)
    const text = await res.text()
    let out = marked.parse(text)
    out = out.replace(/<img src="(?!https?:|\/)([^"]+)"([^>]*)>/g, '<img src="/manual/$1"$2 loading="lazy">')
    html.value = out
    await nextTick()
    buildToc()
  } catch (e) {
    error.value = '手册内容加载失败。本地开发请先执行 npm run sync:manual（dev/build 已自动同步）；生产环境请确认发版制品包含 /manual 静态目录。'
  } finally {
    loading.value = false
  }
})

function buildToc() {
  const el = articleRef.value
  if (!el) return
  const items = []
  let i = 0
  el.querySelectorAll('h2, h3').forEach(h => {
    h.id = 'sec-' + ++i
    items.push({ id: h.id, level: Number(h.tagName[1]), text: h.textContent })
  })
  toc.value = items
  const observer = new IntersectionObserver(entries => {
    const vis = entries
      .filter(e => e.isIntersecting)
      .sort((a, b) => a.boundingClientRect.top - b.boundingClientRect.top)
    if (vis[0]) activeId.value = vis[0].target.id
  }, { rootMargin: '-64px 0px -70% 0px' })
  items.forEach(t => observer.observe(document.getElementById(t.id)))
}

function scrollTo(id) {
  const behavior = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth'
  document.getElementById(id)?.scrollIntoView({ behavior, block: 'start' })
  activeId.value = id
}
</script>

<style lang="scss" scoped>
.manual {
  height: 100vh;
  display: flex;
  flex-direction: column;
  background: var(--el-bg-color);
  color: var(--el-text-color-primary);
}

.manual-header {
  flex-shrink: 0;
  height: 56px;
  padding: 0 var(--br-space-6);
  display: flex;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--br-border);
  background: var(--el-bg-color);

  .manual-brand {
    display: flex;
    align-items: center;
    gap: var(--br-space-3);
    img {
      height: 32px;
      width: auto;
    }
    span {
      font-size: 16px;
      font-weight: 600;
      letter-spacing: 1px;
    }
  }

  .manual-back {
    font-size: 14px;
    color: var(--el-color-primary);
    text-decoration: none;
    &:hover {
      text-decoration: underline;
    }
  }
}

.manual-body {
  flex: 1;
  display: flex;
  min-height: 0;
}

.manual-toc {
  width: 252px;
  flex-shrink: 0;
  overflow-y: auto;
  padding: var(--br-space-5) 0 var(--br-space-6) 0;
  border-right: 1px solid var(--br-border);

  .toc-item {
    display: block;
    padding: 6px var(--br-space-5);
    font-size: 13px;
    line-height: 1.5;
    color: var(--el-text-color-regular);
    cursor: pointer;
    border-left: 2px solid transparent;
    text-decoration: none;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;

    &.toc-3 {
      padding-left: calc(var(--br-space-5) + 16px);
      font-size: 12px;
      color: var(--el-text-color-secondary);
    }

    &:hover {
      color: var(--el-color-primary);
    }

    &.active {
      color: var(--el-color-primary);
      border-left-color: var(--el-color-primary);
      background: var(--el-color-primary-light-9);
    }
  }
}

.manual-main {
  flex: 1;
  overflow-y: auto;
  padding: var(--br-space-6);
  scroll-behavior: smooth;
}

.manual-error {
  max-width: 640px;
  margin: 80px auto;
  padding: var(--br-space-5);
  border: 1px dashed var(--br-border);
  border-radius: var(--br-radius-lg, 8px);
  color: var(--el-text-color-secondary);
  line-height: 1.7;
}

.markdown-body {
  max-width: 920px;
  margin: 0 auto;
  line-height: 1.75;
  font-size: 14px;

  :deep(h1) {
    font-size: 26px;
    margin: 0 0 var(--br-space-5);
  }
  :deep(h2) {
    font-size: 20px;
    margin: 40px 0 var(--br-space-4);
    padding-bottom: 8px;
    border-bottom: 1px solid var(--br-border);
    scroll-margin-top: 24px;
  }
  :deep(h3) {
    font-size: 16px;
    margin: 28px 0 var(--br-space-3);
    scroll-margin-top: 24px;
  }
  :deep(p) {
    margin: 0 0 var(--br-space-4);
  }
  :deep(img) {
    max-width: 100%;
    margin: var(--br-space-3) 0;
    border: 1px solid var(--br-border);
    border-radius: var(--br-radius-lg, 8px);
    box-shadow: 0 4px 16px rgba(0, 0, 0, 0.08);
  }
  :deep(table) {
    width: 100%;
    margin: var(--br-space-3) 0 var(--br-space-5);
    border-collapse: collapse;
    font-size: 13px;
    th, td {
      border: 1px solid var(--br-border);
      padding: 8px 12px;
      text-align: left;
    }
    th {
      background: var(--el-fill-color-light);
      font-weight: 600;
    }
  }
  :deep(code) {
    padding: 2px 6px;
    border-radius: 4px;
    background: var(--el-fill-color-light);
    font-size: 13px;
  }
  :deep(pre) {
    padding: var(--br-space-4);
    border-radius: var(--br-radius-lg, 8px);
    background: var(--el-fill-color-light);
    overflow-x: auto;
    code {
      padding: 0;
      background: none;
    }
  }
  :deep(blockquote) {
    margin: var(--br-space-3) 0 var(--br-space-5);
    padding: 8px var(--br-space-4);
    border-left: 3px solid var(--el-color-primary);
    background: var(--el-fill-color-lighter);
    color: var(--el-text-color-regular);
    p:last-child {
      margin-bottom: 0;
    }
  }
  :deep(ul), :deep(ol) {
    padding-left: 24px;
    margin: 0 0 var(--br-space-4);
  }
  :deep(hr) {
    border: none;
    border-top: 1px solid var(--br-border);
    margin: var(--br-space-6) 0;
  }
}

@media (max-width: 992px) {
  .manual-toc {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .manual-main {
    scroll-behavior: auto;
  }
}
</style>
