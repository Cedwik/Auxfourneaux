//! Lecture d'une page ou d'une image sur Internet pour l'import de recettes, avec garde-fous :
//! http/https seulement, adresses internes refusées (même après résolution DNS et après redirection),
//! 3 redirections au plus, temps et taille plafonnés.

use std::io::Read;
use std::net::{IpAddr, SocketAddr, ToSocketAddrs};
use std::time::Duration;

pub const PAGE_MAX: u64 = 3 * 1024 * 1024;
pub const IMAGE_MAX: u64 = 8 * 1024 * 1024;

/// Adresse joignable sur Internet ? (refuse boucle locale, réseau privé, Tailscale, lien local, multidiffusion…)
pub fn public_ip(ip: &IpAddr) -> bool {
    match ip {
        IpAddr::V4(v) => {
            let o = v.octets();
            !(v.is_private()
                || v.is_loopback()
                || v.is_link_local()
                || v.is_broadcast()
                || v.is_documentation()
                || v.is_unspecified()
                || v.is_multicast()
                || o[0] == 0
                || (o[0] == 100 && (64..128).contains(&o[1])) // 100.64/10 : Tailscale et CGNAT
                || (o[0] == 192 && o[1] == 0 && o[2] == 0)
                || (o[0] == 198 && (o[1] == 18 || o[1] == 19))
                || o[0] >= 240)
        }
        IpAddr::V6(v) => {
            if let Some(v4) = v.to_ipv4_mapped() {
                return public_ip(&IpAddr::V4(v4));
            }
            let s = v.segments();
            let v4_at = |hi: u16, lo: u16| IpAddr::V4(std::net::Ipv4Addr::new((hi >> 8) as u8, hi as u8, (lo >> 8) as u8, lo as u8));
            // adresses IPv6 qui contiennent une adresse IPv4 : on juge l'IPv4
            if s[..6] == [0, 0, 0, 0, 0, 0] && !v.is_loopback() && !v.is_unspecified() {
                return public_ip(&v4_at(s[6], s[7])); // ::a.b.c.d (compatible)
            }
            if s[..6] == [0x64, 0xff9b, 0, 0, 0, 0] {
                return public_ip(&v4_at(s[6], s[7])); // NAT64
            }
            if s[0] == 0x2002 {
                return public_ip(&v4_at(s[1], s[2])); // 6to4
            }
            !(v.is_loopback()
                || (s[0] == 0x64 && s[1] == 0xff9b) // NAT64 local (64:ff9b:1::/48)
                || (s[0] == 0x2001 && s[1] == 0) // Teredo : IPv4 cachée
                || (s[0] & 0xffc0) == 0xfec0 // site local (ancien)
                || v.is_unspecified()
                || v.is_multicast()
                || (s[0] & 0xfe00) == 0xfc00 // unique local
                || (s[0] & 0xffc0) == 0xfe80 // lien local
                || (s[0] == 0x2001 && s[1] == 0x0db8))
        }
    }
}

fn allow_local() -> bool {
    // Réservé aux tests automatiques (pages servies sur la machine) ; jamais dans l'image publiée.
    std::env::var("FOURNEAUX_TEST_RESEAU_LOCAL").map(|v| v == "1").unwrap_or(false)
}

fn resolve(netloc: &str) -> std::io::Result<Vec<SocketAddr>> {
    let all: Vec<SocketAddr> = netloc.to_socket_addrs()?.collect();
    let ok: Vec<SocketAddr> = all.into_iter().filter(|a| allow_local() || public_ip(&a.ip())).collect();
    if ok.is_empty() {
        return Err(std::io::Error::new(std::io::ErrorKind::PermissionDenied, "adresse interne refusée"));
    }
    Ok(ok)
}

pub struct Fetched {
    pub body: Vec<u8>,
    pub url: String,
}

fn origin(url: &str) -> Option<String> {
    let (scheme, rest) = url.split_once("://")?;
    let host = rest.split(['/', '?', '#']).next()?;
    Some(format!("{scheme}://{host}"))
}

/// Vérifie la forme de l'adresse : http(s), un nom d'hôte, pas d'identifiants dedans.
pub fn check_url(url: &str) -> Result<(), String> {
    let u = url.trim();
    if u.len() > 2000 {
        return Err("Adresse trop longue.".into());
    }
    let rest = u
        .strip_prefix("https://")
        .or_else(|| u.strip_prefix("http://"))
        .ok_or("Seules les adresses http:// ou https:// sont acceptées.")?;
    let host = rest.split(['/', '?', '#']).next().unwrap_or("");
    if host.is_empty() || host.contains('@') || u.chars().any(|c| c.is_whitespace() || c.is_control()) {
        return Err("Adresse incorrecte.".into());
    }
    Ok(())
}

pub fn get(url: &str, max: u64, accept: &str) -> Result<Fetched, String> {
    let agent = ureq::AgentBuilder::new()
        .resolver(resolve)
        .redirects(0)
        .timeout(Duration::from_secs(12))
        .user_agent("Mozilla/5.0 (Linux; Android 14) AuxFourneaux/1.0")
        .build();
    let mut current = url.trim().to_string();
    for _ in 0..=3 {
        check_url(&current)?;
        let resp = match agent.get(&current).set("Accept", accept).set("Accept-Language", "fr-BE,fr;q=0.9").call() {
            Ok(r) => r,
            Err(ureq::Error::Status(code, _)) => return Err(format!("Le site a répondu {code}.")),
            Err(e) => {
                let m = e.to_string();
                return Err(if m.contains("interne") { "Cette adresse n'est pas autorisée.".into() } else { "Site injoignable.".into() });
            }
        };
        let status = resp.status();
        if (300..400).contains(&status) {
            let loc = resp.header("Location").unwrap_or("").trim().to_string();
            current = if loc.starts_with("http://") || loc.starts_with("https://") {
                loc
            } else if loc.starts_with('/') && !loc.starts_with("//") {
                format!("{}{}", origin(&current).ok_or("Redirection incorrecte.")?, loc)
            } else {
                return Err("Redirection incorrecte.".into());
            };
            continue;
        }
        if let Some(len) = resp.header("Content-Length").and_then(|l| l.parse::<u64>().ok()) {
            if len > max {
                return Err("Fichier trop gros.".into());
            }
        }
        let mut body = Vec::new();
        resp.into_reader().take(max + 1).read_to_end(&mut body).map_err(|_| "Lecture interrompue.".to_string())?;
        if body.len() as u64 > max {
            return Err("Fichier trop gros.".into());
        }
        return Ok(Fetched { body, url: current });
    }
    Err("Trop de redirections.".into())
}

/// Type d'image reconnu à ses premiers octets (on ne croit pas l'extension ni l'en-tête).
pub fn image_ext(b: &[u8]) -> Option<&'static str> {
    if b.starts_with(&[0xFF, 0xD8, 0xFF]) {
        Some("jpg")
    } else if b.starts_with(&[0x89, b'P', b'N', b'G', 0x0D, 0x0A, 0x1A, 0x0A]) {
        Some("png")
    } else if b.len() > 12 && &b[0..4] == b"RIFF" && &b[8..12] == b"WEBP" {
        Some("webp")
    } else if b.starts_with(b"GIF87a") || b.starts_with(b"GIF89a") {
        Some("gif")
    } else {
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn adresses() {
        for bad in ["127.0.0.1", "10.1.2.3", "192.168.1.10", "172.16.0.1", "100.101.102.103", "169.254.1.1", "0.0.0.0", "::1", "fd00::1", "fe80::1", "::ffff:192.168.0.1"] {
            assert!(!public_ip(&bad.parse().unwrap()), "{bad}");
        }
        for good in ["8.8.8.8", "151.101.1.1", "2a00:1450:4007::1"] {
            assert!(public_ip(&good.parse().unwrap()), "{good}");
        }
        assert!(check_url("https://www.marmiton.org/recettes/x.aspx").is_ok());
        assert!(check_url("file:///etc/passwd").is_err());
        assert!(check_url("http://user:pw@exemple.org/").is_err());
        assert!(check_url("javascript:alert(1)").is_err());
        assert_eq!(image_ext(&[0xFF, 0xD8, 0xFF, 0xE0]), Some("jpg"));
        assert_eq!(image_ext(b"<svg"), None);
    }

    #[test]
    fn refuse_le_reseau_interne() {
        // Sans la variable de test, une adresse de la machine elle-même est refusée avant toute connexion.
        std::env::remove_var("FOURNEAUX_TEST_RESEAU_LOCAL");
        let e = get("http://127.0.0.1:9/", 1000, "*/*").err().unwrap();
        assert_eq!(e, "Cette adresse n'est pas autorisée.");
    }
}

#[cfg(test)]
mod tests_ipv6 {
    use super::public_ip;
    use std::net::IpAddr;

    #[test]
    fn ipv6_qui_cachent_une_adresse_interne() {
        for a in ["::7f00:1", "::a00:1", "64:ff9b::a00:1", "64:ff9b::7f00:1", "2002:c0a8:101::1", "2002:7f00:1::", "fec0::1", "2001:0::1", "64:ff9b:1::1", "::1", "fe80::1", "fd00::1"] {
            assert!(!public_ip(&a.parse::<IpAddr>().unwrap()), "{a} devrait être refusée");
        }
        for a in ["2a00:1450:4007:80f::200e", "64:ff9b::808:808", "2002:808:808::1"] {
            assert!(public_ip(&a.parse::<IpAddr>().unwrap()), "{a} devrait être acceptée");
        }
    }
}
