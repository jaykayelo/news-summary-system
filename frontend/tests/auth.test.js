import { describe, it, expect, beforeEach } from 'vitest'
import { resolveGuard, isTokenExpired, safeRedirect, saveSession, clearSession, getToken, migrateRememberedUser } from '../src/utils/auth'

const b64 = o => btoa(JSON.stringify(o)).replace(/=+$/, '')
const jwt = exp => `Bearer ${b64({ alg: 'HS256' })}.${b64({ userId: 1, exp })}.sig`
const NOW = 1_800_000_000_000
const valid = jwt(NOW / 1000 + 3600)
const expired = jwt(NOW / 1000 - 10)

describe('resolveGuard', () => {
  it('未登录访问受保护页面 → 去登录页并带上回跳地址', () => {
    expect(resolveGuard({ path: '/history', fullPath: '/history?x=1' }, { token: null, role: null, now: NOW }))
      .toBe('/login?redirect=%2Fhistory%3Fx%3D1')
  })
  it('token 过期等同未登录', () => {
    expect(resolveGuard({ path: '/home', fullPath: '/home' }, { token: expired, role: 'user', now: NOW })).toMatch(/^\/login/)
  })
  it('普通用户进不了 /admin', () => {
    expect(resolveGuard({ path: '/admin', meta: { admin: true } }, { token: valid, role: 'user', now: NOW })).toBe('/welcome')
  })
  it('管理员可以进 /admin', () => {
    expect(resolveGuard({ path: '/admin', meta: { admin: true } }, { token: valid, role: 'admin', now: NOW })).toBe(true)
  })
  it('已登录再打开登录页 → 按角色跳走', () => {
    expect(resolveGuard({ path: '/login' }, { token: valid, role: 'user', now: NOW })).toBe('/welcome')
    expect(resolveGuard({ path: '/register' }, { token: valid, role: 'admin', now: NOW })).toBe('/admin')
  })
  it('未登录可以打开登录和注册页', () => {
    expect(resolveGuard({ path: '/register' }, { token: null, role: null, now: NOW })).toBe(true)
  })
})

describe('token 工具', () => {
  it('解析 exp；坏 token 视为过期', () => {
    expect(isTokenExpired(valid, NOW)).toBe(false)
    expect(isTokenExpired(expired, NOW)).toBe(true)
    expect(isTokenExpired('Bearer garbage', NOW)).toBe(true)
  })
  it('safeRedirect 只接受站内路径', () => {
    expect(safeRedirect('/history', '/welcome')).toBe('/history')
    expect(safeRedirect('https://evil.com', '/welcome')).toBe('/welcome')
    expect(safeRedirect('//evil.com', '/welcome')).toBe('/welcome')
    expect(safeRedirect(undefined, '/welcome')).toBe('/welcome')
  })
})

describe('本地会话', () => {
  beforeEach(() => localStorage.clear())
  it('不保存密码；退出时全部清掉', () => {
    saveSession({ token: 'Bearer abc', userId: 7, username: 'alice', role: 'admin', nickname: '小艾' })
    expect(getToken()).toBe('Bearer abc')
    expect(localStorage.getItem('user_role')).toBe('admin')
    expect(Object.values({ ...localStorage }).join('|')).not.toMatch(/password/i)
    clearSession()
    expect(getToken()).toBeNull()
    expect(localStorage.getItem('user_name')).toBeNull()
  })
  it('旧版「记住密码」迁移：只留用户名，删掉明文密码', () => {
    localStorage.setItem('remembered_user', JSON.stringify({ username: 'bob', password: 'secret123' }))
    migrateRememberedUser()
    expect(localStorage.getItem('remembered_user')).toBeNull()
    expect(localStorage.getItem('remembered_username')).toBe('bob')
  })
})
