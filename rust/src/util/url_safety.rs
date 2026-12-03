use crate::error::AppError;
use std::net::{IpAddr, Ipv4Addr, Ipv6Addr, ToSocketAddrs};
use std::sync::{Arc, Mutex, OnceLock};

/// 测试可替换的 DNS 解析。返回该主机的全部地址。
pub type Resolver = Arc<dyn Fn(&str) -> Result<Vec<IpAddr>, String> + Send + Sync>;

fn global_override() -> &'static Mutex<Option<Resolver>> {
    static CELL: OnceLock<Mutex<Option<Resolver>>> = OnceLock::new();
    CELL.get_or_init(|| Mutex::new(None))
}

pub fn default_resolver() -> Resolver {
    Arc::new(|host: &str| {
        let host = host.trim_matches(|c| c == '[' || c == ']');
        (host, 0u16)
            .to_socket_addrs()
            .map(|it| it.map(|a| a.ip()).collect::<Vec<_>>())
            .map_err(|e| e.to_string())
    })
}

/// 与 Java `UrlSafety.setResolverForTest` 相同：后续 `check` 使用该解析器（测完务必 `set_resolver_for_test(None)`）。
pub fn set_resolver_for_test(r: Option<Resolver>) {
    *global_override().lock().expect("resolver lock") = r;
}

fn active_resolver(fallback: Option<&Resolver>) -> Resolver {
    if let Ok(g) = global_override().lock() {
        if let Some(r) = g.clone() {
            return r;
        }
    }
    fallback.cloned().unwrap_or_else(default_resolver)
}

/// 规范化并校验，返回可抓取的 URL。
pub fn check(raw: &str) -> Result<String, AppError> {
    check_with(raw, None)
}

pub fn check_with(raw: &str, resolver: Option<&Resolver>) -> Result<String, AppError> {
    let raw = raw.trim();
    if raw.is_empty() {
        return Err(AppError::bad("网址不能为空"));
    }
    let url = if looks_like_scheme(raw) {
        raw.to_string()
    } else {
        format!("https://{raw}")
    };
    let parsed = url::Url::parse(&url).map_err(|_| AppError::bad("网址格式不正确"))?;
    let scheme = parsed.scheme().to_ascii_lowercase();
    if scheme != "http" && scheme != "https" {
        return Err(AppError::bad("只支持 http / https 网址"));
    }
    if parsed.username() != "" || parsed.password().is_some() {
        return Err(AppError::bad("网址中不能包含用户名或密码"));
    }
    let host = parsed.host_str().filter(|h| !h.is_empty()).ok_or_else(|| AppError::bad("网址缺少域名"))?;
    match parsed.port() {
        None => {}
        Some(80) | Some(443) | Some(8080) | Some(8443) => {}
        Some(_) => return Err(AppError::bad("不支持该端口")),
    }
    let resolver = active_resolver(resolver);
    let addrs = resolver(host).map_err(|_| AppError::bad("DNS解析失败，请检查网址拼写"))?;
    if addrs.is_empty() {
        return Err(AppError::bad("DNS解析失败，请检查网址拼写"));
    }
    for a in &addrs {
        if is_blocked(*a) {
            return Err(AppError::bad("不允许抓取内网或本机地址"));
        }
    }
    Ok(parsed.to_string())
}

fn looks_like_scheme(s: &str) -> bool {
    // (?i)^[a-z][a-z0-9+.-]*://
    let bytes = s.as_bytes();
    if bytes.is_empty() || !bytes[0].is_ascii_alphabetic() {
        return false;
    }
    let mut i = 1;
    while i < bytes.len() {
        let c = bytes[i];
        if c.is_ascii_alphanumeric() || c == b'+' || c == b'-' || c == b'.' {
            i += 1;
            continue;
        }
        break;
    }
    s[i..].starts_with("://")
}

pub fn is_blocked(ip: IpAddr) -> bool {
    match ip {
        IpAddr::V4(v) => is_blocked_v4(v),
        IpAddr::V6(v) => is_blocked_v6(v),
    }
}

fn is_blocked_v4(a: Ipv4Addr) -> bool {
    if a.is_loopback() || a.is_unspecified() || a.is_link_local() || a.is_private() || a.is_multicast() || a.is_broadcast() {
        return true;
    }
    let o = a.octets();
    if o[0] == 0 {
        return true; // 0.0.0.0/8
    }
    if o[0] == 100 && (64..=127).contains(&o[1]) {
        return true; // 100.64.0.0/10
    }
    if o[0] == 192 && o[1] == 0 && o[2] == 0 {
        return true; // 192.0.0.0/24
    }
    if o[0] == 198 && (o[1] == 18 || o[1] == 19) {
        return true; // 198.18.0.0/15
    }
    if o[0] >= 240 {
        return true;
    }
    false
}

fn is_blocked_v6(a: Ipv6Addr) -> bool {
    if a.is_loopback() || a.is_unspecified() || a.is_multicast() {
        return true;
    }
    let o = a.octets();
    // link-local fe80::/10
    if o[0] == 0xfe && (o[1] & 0xc0) == 0x80 {
        return true;
    }
    // deprecated site-local fec0::/10
    if o[0] == 0xfe && (o[1] & 0xc0) == 0xc0 {
        return true;
    }
    // fc00::/7 ULA
    if o[0] & 0xfe == 0xfc {
        return true;
    }
    // IPv4-mapped ::ffff:a.b.c.d
    if let Some(v4) = a.to_ipv4_mapped() {
        return is_blocked_v4(v4);
    }
    false
}

/// 解析形如 "127.0.0.1" / "::1" / "::ffff:127.0.0.1" 的字面量（测试用）。
pub fn parse_ip_literal(s: &str) -> Result<IpAddr, AppError> {
    s.parse().map_err(|_| AppError::bad("bad ip"))
}
