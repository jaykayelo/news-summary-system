// 把后端返回的摘要详情整理成页面直接可用的结构。
// 只使用后端真实保存的数据：缺什么就标记缺什么，绝不用随机数补。

const num = v => (typeof v === 'number' && Number.isFinite(v) ? v : (v != null && v !== '' && Number.isFinite(Number(v)) ? Number(v) : null))

export function normalizeMatrix(raw) {
  const m = raw && (raw.similarityMatrix || raw.similarity_matrix)
  if (!m || !Array.isArray(m.data) || m.data.length === 0) return null
  const rows = m.data
  // 兼容两种形状：N×N 方阵，或 [i, j, v] 三元组列表
  if (rows.every(r => Array.isArray(r) && r.length === 3) && rows.length !== 3) {
    const size = num(m.size) || Math.max(...rows.map(r => Math.max(r[0], r[1]))) + 1
    const cells = rows.map(([i, j, v]) => [i, j, num(v) ?? 0])
    return { size, labels: m.labels || Array.from({ length: size }, (_, i) => `S${i + 1}`), cells, edgeCount: num(m.edge_count ?? m.edgeCount) }
  }
  const size = rows.length
  if (!rows.every(r => Array.isArray(r) && r.length === size)) return null
  const cells = []
  for (let i = 0; i < size; i++) for (let j = 0; j < size; j++) cells.push([i, j, num(rows[i][j]) ?? 0])
  return { size, labels: m.labels || Array.from({ length: size }, (_, i) => `S${i + 1}`), cells, edgeCount: num(m.edge_count ?? m.edgeCount) }
}

export function normalizeKeywords(list) {
  if (!Array.isArray(list)) return []
  return list.map(k => {
    if (typeof k === 'string') return { word: k, weight: null }
    if (Array.isArray(k)) return { word: String(k[0]), weight: num(k[1]) }
    return { word: String(k.word ?? k.name ?? ''), weight: num(k.weight ?? k.value) }
  }).filter(k => k.word)
}

export function normalizeSentences(raw) {
  const all = raw.all_sentences || raw.allSentences
  const picked = Array.isArray(raw.sentences) ? raw.sentences : []
  const pickedIdx = new Set(picked.map(s => s.index))
  const src = Array.isArray(all) && all.length ? all : picked
  return src.map(s => ({
    index: s.index,
    text: s.text || '',
    score: num(s.final_score ?? s.score),
    positionWeight: num(s.position_weight ?? s.positionWeight),
    selected: s.selected ?? pickedIdx.has(s.index)
  })).sort((a, b) => a.index - b.index)
}

/** 后端详情 → 页面模型 */
export function normalizeSummary(raw) {
  if (!raw) return null
  const sentences = raw.hasVisualization === false ? [] : normalizeSentences(raw)
  const selected = sentences.filter(s => s.selected)
  const stats = raw.stats || {}
  return {
    id: raw.recordId ?? raw.id ?? null,
    title: raw.title || '',
    category: raw.category || '',
    originalText: raw.originalText || '',
    summaryText: raw.summaryText || '',
    score: num(raw.score),
    createTime: raw.createTime || '',
    processTime: num(raw.processTime),
    stats: {
      originalLength: num(stats.originalLength),
      summaryLength: num(stats.summaryLength),
      compressionRatio: num(stats.compressionRatio),
      totalSentences: num(stats.totalSentences),
      iterations: num(stats.iterations)
    },
    params: raw.algorithmParams || null,
    hasVisualization: raw.hasVisualization !== false && sentences.length > 0,
    ranked: raw.ranked !== false,
    sentences,
    summarySentences: selected.length ? selected : [],
    keywords: normalizeKeywords(raw.keywords),
    matrix: raw.hasVisualization === false ? null : normalizeMatrix(raw)
  }
}

/** 把原文中被选入摘要的句子切出来，返回 [{text, mark, order}] 片段，页面用文本节点渲染（不拼 HTML） */
export function highlightSegments(text, sentences) {
  if (!text) return []
  const targets = sentences
    .filter(s => s.selected && s.text && s.text.trim().length >= 4)
    .map((s, i) => ({ t: s.text.trim(), order: i + 1 }))
  const hits = []
  for (const { t, order } of targets) {
    const at = text.indexOf(t)
    if (at >= 0) hits.push({ start: at, end: at + t.length, order })
  }
  hits.sort((a, b) => a.start - b.start)
  const out = []
  let pos = 0
  for (const h of hits) {
    if (h.start < pos) continue
    if (h.start > pos) out.push({ text: text.slice(pos, h.start), mark: false })
    out.push({ text: text.slice(h.start, h.end), mark: true, order: h.order })
    pos = h.end
  }
  if (pos < text.length) out.push({ text: text.slice(pos), mark: false })
  return out
}
