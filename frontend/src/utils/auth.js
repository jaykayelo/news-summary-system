// 登录状态与路由守卫逻辑（纯函数，便于单元测试）
//
// 只在 localStorage 保存 token 与展示用的用户名/角色；
// 真正的身份与权限由后端按 token 判定，这里的角色只用来决定显示哪些页面。

// 与各页面沿用的键名保持一致
const KEYS = ['token', 'user_id', 'user_name', 'user_role', 'user_nickname',
  // 旧版本残留的键
  'userId', 'latestSummary', 'latestHistoryId', 'summaryFromHistory']

export function saveSession(data, storage = localStorage) {
  storage.setItem('token', data.token)
  storage.setItem('user_id', String(data.userId ?? ''))
  storage.setItem('user_name', data.username ?? '')
  storage.setItem('user_role', data.role === 'admin' ? 'admin' : 'user')
  storage.setItem('user_nickname', data.nickname || data.realName || data.username || '')
}

export function clearSession(storage = localStorage) {
  KEYS.forEach(k => storage.removeItem(k))
  // 旧版本「记住密码」曾把明文密码存在这里
  storage.removeItem('remembered_user')
}

export function getToken(storage = localStorage) {
  const t = storage.getItem('token')
  if (!t || t === 'undefined' || t === 'null' || t === 'dummy-token') return null
  return t.startsWith('Bearer ') ? t : 'Bearer ' + t
}

/** 解析 JWT 载荷里的过期时间（不验签，只用来提前跳登录页） */
export function isTokenExpired(token, now = Date.now()) {
  if (!token) return true
  try {
    const raw = token.replace(/^Bearer\s+/, '').split('.')[1]
    const json = JSON.parse(atob(raw.replace(/-/g, '+').replace(/_/g, '/')))
    return typeof json.exp === 'number' ? json.exp * 1000 <= now : false
  } catch {
    return true
  }
}

export function getRole(storage = localStorage) {
  return storage.getItem('user_role') === 'admin' ? 'admin' : 'user'
}

/** 旧版把明文密码存在 remembered_user，启动时只保留用户名 */
export function migrateRememberedUser(storage = localStorage) {
  const raw = storage.getItem('remembered_user')
  if (!raw) return
  try {
    const { username } = JSON.parse(raw)
    if (username) storage.setItem('remembered_username', username)
  } catch { /* ignore */ }
  storage.removeItem('remembered_user')
}

export const PUBLIC_PATHS = ['/login', '/register']

/**
 * 路由守卫判定：返回 true 放行，或返回要跳转的路径
 * @param {{path:string, fullPath?:string, meta?:{admin?:boolean}}} to
 * @param {{token:string|null, role:string|null, now?:number}} session
 */
export function resolveGuard(to, session) {
  const loggedIn = !!session.token && !isTokenExpired(session.token, session.now)
  if (PUBLIC_PATHS.includes(to.path)) {
    return loggedIn ? (session.role === 'admin' ? '/admin' : '/welcome') : true
  }
  if (!loggedIn) {
    const back = to.fullPath && to.fullPath !== '/' ? `?redirect=${encodeURIComponent(to.fullPath)}` : ''
    return '/login' + back
  }
  if (to.meta && to.meta.admin && session.role !== 'admin') return '/welcome'
  return true
}

/** 登录后的跳转：只允许站内相对路径，防止 ?redirect=https://evil 之类 */
export function safeRedirect(raw, fallback) {
  if (typeof raw !== 'string' || !raw.startsWith('/') || raw.startsWith('//') || raw.startsWith('/\\')) return fallback
  return raw
}
