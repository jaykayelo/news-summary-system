mod common;
use common::url_lock;
use news_summary_system::util::url_safety::{check, set_resolver_for_test, Resolver};
use std::net::IpAddr;
use std::sync::Arc;

fn resolve_to(ip: &str) {
    let ip: IpAddr = ip.parse().expect(ip);
    let r: Resolver = Arc::new(move |_h| Ok(vec![ip]));
    set_resolver_for_test(Some(r));
}

#[test]
fn public_address_passes_and_scheme_is_added() {
    let _g = url_lock();
    resolve_to("93.184.216.34");
    assert_eq!(check("example.com/news/1").unwrap(), "https://example.com/news/1");
    assert!(check("http://example.com/a").unwrap().starts_with("http://"));
    set_resolver_for_test(None);
}

#[test]
fn internal_addresses_are_blocked() {
    let _g = url_lock();
    for ip in ["127.0.0.1","10.0.0.5","172.16.3.4","192.168.1.1","169.254.169.254","100.100.1.1","0.0.0.0","::1","fd00::1","fe80::1","::ffff:127.0.0.1"] {
        resolve_to(ip);
        let e = check("http://evil.test/").unwrap_err();
        assert!(e.message.contains("内网"), "{ip} => {}", e.message);
    }
    set_resolver_for_test(None);
}

#[test]
fn other_schemes_ports_and_credentials_are_rejected() {
    let _g = url_lock();
    resolve_to("93.184.216.34");
    assert!(check("file:///etc/passwd").is_err());
    assert!(check("ftp://example.com/").is_err());
    assert!(check("http://example.com:22/").is_err());
    assert!(check("http://user:pw@example.com/").is_err());
    set_resolver_for_test(None);
}
