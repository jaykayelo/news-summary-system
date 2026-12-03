package com.summary.util;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;

/**
 * 抓取网址安全校验（防 SSRF）
 *
 * <p>只允许 http/https、默认或常见端口；域名解析出的每个地址都不能是
 * 本机、内网、链路本地、组播、运营商 NAT（100.64/10）或 IPv6 ULA（fc00::/7）。
 * 每次重定向都要重新校验。
 *
 * <p>局限：校验与真正连接之间存在 DNS 重绑定的时间窗，毕设场景下可接受，已在文档注明。
 */
public final class UrlSafety {

    private UrlSafety() {}

    /** 测试可替换的 DNS 解析 */
    public interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static volatile Resolver resolver = InetAddress::getAllByName;

    public static void setResolverForTest(Resolver r) {
        resolver = r == null ? InetAddress::getAllByName : r;
    }

    /** 规范化并校验，返回可抓取的 URL；不合法抛 IllegalArgumentException（提示可直接展示给用户） */
    public static String check(String raw) {
        if (raw == null || raw.trim().isEmpty()) throw new IllegalArgumentException("网址不能为空");
        String url = raw.trim();
        if (!url.matches("(?i)^[a-z][a-z0-9+.-]*://.*")) url = "https://" + url;
        URI uri;
        try {
            uri = new URI(url);
        } catch (Exception e) {
            throw new IllegalArgumentException("网址格式不正确");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IllegalArgumentException("只支持 http / https 网址");
        }
        if (uri.getRawUserInfo() != null) throw new IllegalArgumentException("网址中不能包含用户名或密码");
        String host = uri.getHost();
        if (host == null || host.isEmpty()) throw new IllegalArgumentException("网址缺少域名");
        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443 && port != 8080 && port != 8443) {
            throw new IllegalArgumentException("不支持该端口");
        }
        InetAddress[] addrs;
        try {
            addrs = resolver.resolve(host.startsWith("[") ? host.substring(1, host.length() - 1) : host);
        } catch (UnknownHostException e) {
            throw new IllegalArgumentException("DNS解析失败，请检查网址拼写");
        }
        if (addrs == null || addrs.length == 0) throw new IllegalArgumentException("DNS解析失败，请检查网址拼写");
        for (InetAddress a : addrs) {
            if (isBlocked(a)) throw new IllegalArgumentException("不允许抓取内网或本机地址");
        }
        return uri.toString();
    }

    public static boolean isBlocked(InetAddress a) {
        if (a.isLoopbackAddress() || a.isAnyLocalAddress() || a.isLinkLocalAddress()
                || a.isSiteLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            int b0 = b[0] & 0xff, b1 = b[1] & 0xff;
            if (b0 == 0) return true;                               // 0.0.0.0/8
            if (b0 == 100 && b1 >= 64 && b1 <= 127) return true;    // 100.64.0.0/10（CGNAT/Tailscale）
            if (b0 == 192 && b1 == 0 && (b[2] & 0xff) == 0) return true; // 192.0.0.0/24
            if (b0 == 198 && (b1 == 18 || b1 == 19)) return true;   // 198.18.0.0/15
            if (b0 >= 240) return true;                             // 保留与广播
            return false;
        }
        if (a instanceof Inet6Address) {
            if ((b[0] & 0xfe) == 0xfc) return true;                 // fc00::/7
            // IPv4 映射地址 ::ffff:a.b.c.d
            boolean mapped = true;
            for (int i = 0; i < 10; i++) if (b[i] != 0) { mapped = false; break; }
            if (mapped && (b[10] & 0xff) == 0xff && (b[11] & 0xff) == 0xff) {
                try {
                    return isBlocked(InetAddress.getByAddress(new byte[]{b[12], b[13], b[14], b[15]}));
                } catch (UnknownHostException e) {
                    return true;
                }
            }
        }
        return false;
    }
}
