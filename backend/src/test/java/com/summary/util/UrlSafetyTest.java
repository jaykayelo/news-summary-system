package com.summary.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第3项：抓取防 SSRF */
class UrlSafetyTest {

    @AfterEach
    void reset() { UrlSafety.setResolverForTest(null); }

    void resolveTo(String ip) {
        UrlSafety.setResolverForTest(h -> new InetAddress[]{InetAddress.getByName(ip)});
    }

    @Test
    void publicAddressPassesAndSchemeIsAdded() {
        resolveTo("93.184.216.34");
        assertThat(UrlSafety.check("example.com/news/1")).isEqualTo("https://example.com/news/1");
        assertThat(UrlSafety.check("http://example.com/a")).startsWith("http://");
    }

    @Test
    void internalAddressesAreBlocked() {
        for (String ip : new String[]{"127.0.0.1", "10.0.0.5", "172.16.3.4", "192.168.1.1", "169.254.169.254",
                "100.100.1.1", "0.0.0.0", "::1", "fd00::1", "fe80::1", "::ffff:127.0.0.1"}) {
            resolveTo(ip);
            assertThatThrownBy(() -> UrlSafety.check("http://evil.test/")).as(ip)
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("内网");
        }
    }

    @Test
    void otherSchemesPortsAndCredentialsAreRejected() {
        resolveTo("93.184.216.34");
        assertThatThrownBy(() -> UrlSafety.check("file:///etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> UrlSafety.check("ftp://example.com/")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> UrlSafety.check("http://example.com:22/")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> UrlSafety.check("http://user:pw@example.com/")).isInstanceOf(IllegalArgumentException.class);
    }
}
