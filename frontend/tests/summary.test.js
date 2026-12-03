import { describe, it, expect } from 'vitest'
import { normalizeSummary, normalizeMatrix, highlightSegments } from '../src/utils/summary'
import { detectCategory } from '../src/utils/category'

const detail = {
  recordId: 12, title: '统计局发布数据', originalText: '甲句内容在这里。乙句内容在这里。丙句内容在这里。',
  summaryText: '甲句内容在这里。丙句内容在这里。', score: 4, hasVisualization: true, ranked: true,
  stats: { originalLength: 24, summaryLength: 16, compressionRatio: 66.67, totalSentences: 3, iterations: 9 },
  sentences: [{ index: 0, text: '甲句内容在这里。', final_score: 0.4 }, { index: 2, text: '丙句内容在这里。', final_score: 0.35 }],
  all_sentences: [
    { index: 0, text: '甲句内容在这里。', score: 0.4, selected: true },
    { index: 1, text: '乙句内容在这里。', score: 0.25, selected: false },
    { index: 2, text: '丙句内容在这里。', score: 0.35, selected: true }],
  keywords: [{ word: '统计局', weight: 0.9 }, ['经济', 0.5], '数据'],
  similarityMatrix: { size: 3, labels: ['S1', 'S2', 'S3'], data: [[1, 0.2, 0], [0.2, 1, 0.31], [0, 0.31, 1]] }
}

describe('normalizeSummary', () => {
  it('使用后端保存的真实得分和矩阵', () => {
    const m = normalizeSummary(detail)
    expect(m.id).toBe(12)
    expect(m.sentences.map(s => s.score)).toEqual([0.4, 0.25, 0.35])
    expect(m.summarySentences.map(s => s.index)).toEqual([0, 2])
    expect(m.matrix.size).toBe(3)
    expect(m.matrix.cells).toContainEqual([1, 2, 0.31])
    expect(m.keywords).toEqual([{ word: '统计局', weight: 0.9 }, { word: '经济', weight: 0.5 }, { word: '数据', weight: null }])
  })

  it('旧记录没有算法输出：不显示图表，也不造数据', () => {
    const m = normalizeSummary({ recordId: 1, originalText: 'x', summaryText: 'y', hasVisualization: false })
    expect(m.hasVisualization).toBe(false)
    expect(m.matrix).toBeNull()
    expect(m.sentences).toEqual([])
    expect(m.stats.iterations).toBeNull()
  })

  it('兼容 snake_case 的 similarity_matrix 和 [i,j,v] 三元组；形状不对返回 null', () => {
    expect(normalizeMatrix({ similarity_matrix: { size: 4, data: [[0, 1, 0.5], [1, 2, 0.2], [2, 3, 0.1], [0, 3, 0]] } }).cells).toHaveLength(4)
    expect(normalizeMatrix({ similarityMatrix: { data: [[1, 2], [3]] } })).toBeNull()
    expect(normalizeMatrix({})).toBeNull()
  })

  it('同一组输入多次计算结果完全一致（没有随机数）', () => {
    expect(JSON.stringify(normalizeSummary(detail))).toBe(JSON.stringify(normalizeSummary(detail)))
  })
})

describe('highlightSegments', () => {
  it('按原文顺序切出入选句，未入选部分保持原样', () => {
    const m = normalizeSummary(detail)
    const segs = highlightSegments(m.originalText, m.sentences)
    expect(segs.map(s => s.text).join('')).toBe(m.originalText)
    expect(segs.filter(s => s.mark).map(s => s.text)).toEqual(['甲句内容在这里。', '丙句内容在这里。'])
  })
  it('包含 HTML 的文本原样作为文本返回（由模板以文本节点渲染）', () => {
    const segs = highlightSegments('<img src=x onerror=alert(1)>正文句子很长。', [{ text: '正文句子很长。', selected: true }])
    expect(segs[0]).toEqual({ text: '<img src=x onerror=alert(1)>', mark: false })
  })
})

describe('detectCategory', () => {
  it('按关键词识别类别；短文本返回 null', () => {
    expect(detectCategory('国家统计局发布数据，国内生产总值增长，央行降息，股市上涨')).toBe('财经')
    expect(detectCategory('短')).toBeNull()
  })
  it('关键词里的正则特殊字符不会报错', () => {
    expect(() => detectCategory('C++ (测试) [abc] *?+ 一段足够长的文本内容')).not.toThrow()
  })
})
