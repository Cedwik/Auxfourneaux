//! Aux Fourneaux : serveur du site (à installer sur le Zima, joint par Tailscale).
//!
//! Variables d'environnement :
//! - FOURNEAUX_CODE (obligatoire, 8 caractères au moins) : code d'accès du site.
//! - FOURNEAUX_DATA (défaut /data), FOURNEAUX_WEB (défaut /app/web), FOURNEAUX_PORT (défaut 8450).
//! - AF_BUILD, AF_APPLI, AF_DATE : numéro de construction, version de l'appli, date (fournis par GitHub Actions).

mod api;
mod backup;
mod fetch;
mod ideas;
mod parser;
mod qty;
mod reference;
mod store;
mod sync;

use api::{Req, Resp};
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use std::collections::HashMap;
use std::io::Read;
use std::net::IpAddr;
use std::path::PathBuf;
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::{Arc, Mutex};
use std::time::{Duration, Instant};
use store::Data;

const SESSION_DAYS: i64 = 180;
const MAX_TRIES: u32 = 5;
const LOCK_MINUTES: u64 = 15;
const COOKIE: &str = "af_session";

struct Version {
    build: i64,
    appli: String,
    date: String,
    next: AtomicI64,
}

struct App {
    code_hash: [u8; 32],
    data: Mutex<Data>,
    web: PathBuf,
    sessions: Mutex<HashMap<String, i64>>, // empreinte SHA-256 du jeton → date de création (ms)
    tries: Mutex<HashMap<IpAddr, (u32, Instant)>>,
    version: Version,
}

fn sha(b: &[u8]) -> [u8; 32] {
    Sha256::digest(b).into()
}

fn hex(b: &[u8]) -> String {
    b.iter().map(|x| format!("{x:02x}")).collect()
}

/// Comparaison en temps constant (les deux côtés sont des empreintes de même longueur).
fn same(a: &[u8; 32], b: &[u8; 32]) -> bool {
    a.iter().zip(b.iter()).fold(0u8, |acc, (x, y)| acc | (x ^ y)) == 0
}

impl App {
    fn sessions_file(&self) -> PathBuf {
        lock(&self.data).dir().join("sessions.json")
    }

    fn save_sessions(&self, s: &HashMap<String, i64>) {
        if let Ok(b) = serde_json::to_vec(s) {
            let _ = store::write_atomic(&self.sessions_file(), &b);
        }
    }

    fn new_session(&self) -> String {
        let mut raw = [0u8; 32];
        getrandom::getrandom(&mut raw).expect("générateur aléatoire indisponible");
        let token = hex(&raw);
        let mut s = lock(&self.sessions);
        let now = api::now_ms();
        s.retain(|_, t| now - *t < SESSION_DAYS * 86_400_000);
        s.insert(hex(&sha(token.as_bytes())), now);
        self.save_sessions(&s);
        token
    }

    fn session_ok(&self, token: &str) -> bool {
        if token.len() != 64 {
            return false;
        }
        let s = lock(&self.sessions);
        s.get(&hex(&sha(token.as_bytes()))).is_some_and(|t| api::now_ms() - *t < SESSION_DAYS * 86_400_000)
    }

    fn end_session(&self, token: &str) {
        let mut s = lock(&self.sessions);
        s.remove(&hex(&sha(token.as_bytes())));
        self.save_sessions(&s);
    }

    fn locked_out(&self, ip: IpAddr) -> bool {
        let mut t = lock(&self.tries);
        if let Some((n, since)) = t.get(&ip).copied() {
            if since.elapsed() > Duration::from_secs(LOCK_MINUTES * 60) {
                t.remove(&ip);
                return false;
            }
            return n >= MAX_TRIES;
        }
        false
    }

    fn failed(&self, ip: IpAddr) {
        let mut t = lock(&self.tries);
        let e = t.entry(ip).or_insert((0, Instant::now()));
        e.0 += 1;
        e.1 = Instant::now();
    }
}

fn lock<T>(m: &Mutex<T>) -> std::sync::MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|p| p.into_inner())
}

fn header<'a>(rq: &'a tiny_http::Request, name: &str) -> Option<&'a str> {
    rq.headers().iter().find(|h| h.field.as_str().as_str().eq_ignore_ascii_case(name)).map(|h| h.value.as_str())
}

fn cookie(rq: &tiny_http::Request, name: &str) -> Option<String> {
    header(rq, "Cookie")?.split(';').find_map(|c| {
        let (k, v) = c.trim().split_once('=')?;
        (k == name).then(|| v.to_string())
    })
}

fn security_headers(r: &mut Resp) {
    let h = [
        ("Content-Security-Policy", "default-src 'self'; img-src 'self' data: blob:; media-src 'self' data:; style-src 'self'; script-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'"),
        ("X-Content-Type-Options", "nosniff"),
        ("Referrer-Policy", "no-referrer"),
        ("X-Frame-Options", "DENY"),
        ("Permissions-Policy", "camera=(), geolocation=(), microphone=(self)"),
        ("Cross-Origin-Opener-Policy", "same-origin"),
        ("Cross-Origin-Resource-Policy", "same-origin"),
    ];
    for (k, v) in h {
        r.extra.push((k.into(), v.into()));
    }
    if !r.extra.iter().any(|(k, _)| k == "Cache-Control") {
        r.extra.push(("Cache-Control".into(), "no-store".into()));
    }
}

fn send(rq: tiny_http::Request, mut r: Resp) {
    security_headers(&mut r);
    let mut resp = tiny_http::Response::from_data(r.body).with_status_code(r.status);
    if let Ok(h) = tiny_http::Header::from_bytes("Content-Type", r.ctype) {
        resp.add_header(h);
    }
    for (k, v) in r.extra {
        if let Ok(h) = tiny_http::Header::from_bytes(k.as_bytes(), v.as_bytes()) {
            resp.add_header(h);
        }
    }
    let _ = rq.respond(resp);
}

fn content_type(name: &str) -> &'static str {
    match name.rsplit('.').next().unwrap_or("") {
        "html" => "text/html; charset=utf-8",
        "css" => "text/css; charset=utf-8",
        "js" => "text/javascript; charset=utf-8",
        "json" | "webmanifest" => "application/manifest+json",
        "png" => "image/png",
        "svg" => "image/svg+xml",
        "jpg" => "image/jpeg",
        "webp" => "image/webp",
        "gif" => "image/gif",
        "ico" => "image/x-icon",
        _ => "application/octet-stream",
    }
}

fn safe_name(n: &str) -> bool {
    !n.is_empty() && n.len() <= 80 && !n.starts_with('.') && n.chars().all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '-' || c == '_')
}

fn static_file(app: &App, name: &str) -> Resp {
    if !safe_name(name) {
        return Resp::err(404, "Introuvable.");
    }
    let path = app.web.join(name);
    let Ok(mut body) = std::fs::read(&path) else { return Resp::err(404, "Introuvable.") };
    if name == "index.html" {
        let v = &app.version;
        let ver = if v.build > 0 { v.build.to_string() } else { "dev".into() };
        let s = String::from_utf8_lossy(&body)
            .replace("__V__", &ver)
            .replace("__APPLI__", &html_attr(&v.appli))
            .replace("__MAJ__", &html_attr(&v.date));
        body = s.into_bytes();
    }
    let mut r = Resp { status: 200, ctype: content_type(name), body, extra: vec![] };
    if name != "index.html" {
        r.extra.push(("Cache-Control".into(), "public, max-age=3600".into()));
    }
    r
}

fn html_attr(s: &str) -> String {
    s.chars().filter(|c| c.is_ascii_alphanumeric() || ".:-T Z".contains(*c)).collect()
}

fn photo(app: &App, name: &str) -> Resp {
    if !safe_name(name) {
        return Resp::err(404, "Introuvable.");
    }
    let path = lock(&app.data).photo_path(name);
    match std::fs::read(&path) {
        Ok(b) => {
            let ct = match fetch::image_ext(&b) {
                Some("jpg") => "image/jpeg",
                Some("png") => "image/png",
                Some("webp") => "image/webp",
                Some("gif") => "image/gif",
                _ => return Resp::err(404, "Introuvable."),
            };
            Resp { status: 200, ctype: ct, body: b, extra: vec![("Cache-Control".into(), "private, max-age=86400".into())] }
        }
        Err(_) => Resp::err(404, "Introuvable."),
    }
}

fn etat(app: &App, connected: bool) -> Value {
    let v = &app.version;
    json!({
        "connecte": connected,
        "version": v.build,
        "appli": v.appli,
        "maj": v.date,
        "suivante": v.next.load(Ordering::Relaxed)
    })
}

fn body_limit(path: &str) -> u64 {
    if path == "/api/sauvegarde" {
        210 * 1024 * 1024
    } else if path == "/api/synchro" {
        30 * 1024 * 1024
    } else if path.starts_with("/api/photo/") || path.starts_with("/api/photo-fichier/") {
        fetch::IMAGE_MAX + 1
    } else {
        2 * 1024 * 1024
    }
}

fn serve(app: &App, mut rq: tiny_http::Request) {
    let method = rq.method().as_str().to_string();
    let full = rq.url().to_string();
    let (path, query) = full.split_once('?').unwrap_or((&full, ""));
    let path = path.to_string();
    let query = query.to_string();
    let ip = rq.remote_addr().map(|a| a.ip()).unwrap_or(IpAddr::from([0, 0, 0, 0]));

    let token = cookie(&rq, COOKIE).unwrap_or_default();
    // Le téléphone (synchronisation à venir) s'identifie par le code dans un en-tête.
    let phone_code = header(&rq, "X-Fourneaux-Code").map(|c| c.to_string());
    if phone_code.is_some() && app.locked_out(ip) {
        return send(rq, Resp::err(429, "Trop d'essais. Réessayez dans 15 minutes."));
    }
    let phone = phone_code.as_deref().map(|c| same(&sha(c.trim().as_bytes()), &app.code_hash)).unwrap_or(false);
    if phone_code.is_some() && !phone {
        app.failed(ip); // un mauvais code par l'en-tête compte comme un mauvais code à la connexion
    }
    let connected = phone || app.session_ok(&token);

    // Fichiers du site (sans données)
    if method == "GET" && !path.starts_with("/api/") && !path.starts_with("/photos/") {
        let name = if path == "/" { "index.html" } else { path.trim_start_matches('/') };
        return send(rq, static_file(app, name));
    }

    // Lecture du corps, plafonnée
    let limit = body_limit(&path);
    if rq.body_length().map_or(false, |l| l as u64 > limit) {
        return send(rq, Resp::err(413, "Envoi trop gros."));
    }
    let mut body = Vec::new();
    if rq.as_reader().take(limit + 1).read_to_end(&mut body).is_err() || body.len() as u64 > limit {
        return send(rq, Resp::err(413, "Envoi trop gros."));
    }

    match (method.as_str(), path.as_str()) {
        ("GET", "/api/etat") => return send(rq, Resp::ok(etat(app, connected))),
        ("POST", "/api/connexion") => {
            if app.locked_out(ip) {
                return send(rq, Resp::err(429, "Trop d'essais. Réessayez dans 15 minutes."));
            }
            let code = serde_json::from_slice::<Value>(&body).ok().and_then(|v| v.get("code").and_then(|c| c.as_str()).map(String::from)).unwrap_or_default();
            if code.is_empty() || !same(&sha(code.trim().as_bytes()), &app.code_hash) {
                app.failed(ip);
                std::thread::sleep(Duration::from_millis(600));
                return send(rq, Resp::err(401, "Code incorrect."));
            }
            lock(&app.tries).remove(&ip);
            let t = app.new_session();
            let mut r = Resp::ok(json!({ "ok": true }));
            r.extra.push((
                "Set-Cookie".into(),
                format!("{COOKIE}={t}; Path=/; HttpOnly; SameSite=Strict; Max-Age={}", SESSION_DAYS * 86400),
            ));
            return send(rq, r);
        }
        ("POST", "/api/deconnexion") => {
            app.end_session(&token);
            let mut r = Resp::ok(json!({ "ok": true }));
            r.extra.push(("Set-Cookie".into(), format!("{COOKIE}=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0")));
            return send(rq, r);
        }
        _ => {}
    }

    if !connected {
        return send(rq, Resp::err(401, "Connexion nécessaire."));
    }
    // Protection contre les requêtes venues d'un autre site : un en-tête que seul notre script envoie.
    if method != "GET" && !phone && header(&rq, "X-Fourneaux").is_none() {
        return send(rq, Resp::err(403, "Requête refusée."));
    }
    if method == "GET" && path.starts_with("/photos/") {
        return send(rq, photo(app, &path[8..]));
    }
    if !path.starts_with("/api/") {
        return send(rq, Resp::err(404, "Introuvable."));
    }
    let req = Req { method: &method, path: &path, query: &query, body: &body };
    send(rq, api::handle(&req, &app.data));
}

/// Version suivante : dernier numéro de construction sur GitHub Actions (dépôt public), toutes les 5 minutes.
fn watch_github(app: Arc<App>) {
    if app.version.build <= 0 {
        return;
    }
    std::thread::spawn(move || {
        let agent = ureq::AgentBuilder::new().timeout(Duration::from_secs(10)).user_agent("auxfourneaux-serveur").build();
        loop {
            let url = "https://api.github.com/repos/Cedwik/auxfourneaux/actions/workflows/publier.yml/runs?branch=main&per_page=5";
            let next = agent
                .get(url)
                .set("Accept", "application/vnd.github+json")
                .call()
                .ok()
                .and_then(|r| r.into_string().ok())
                .and_then(|t| serde_json::from_str::<Value>(&t).ok())
                .and_then(|v| {
                    v["workflow_runs"]
                        .as_array()?
                        .iter()
                        .filter(|r| r["conclusion"].is_null() || r["conclusion"] == "success")
                        .filter_map(|r| r["run_number"].as_i64())
                        .max()
                })
                .unwrap_or(0);
            app.version.next.store(next, Ordering::Relaxed);
            std::thread::sleep(Duration::from_secs(300));
        }
    });
}

fn main() {
    let code = std::env::var("FOURNEAUX_CODE").unwrap_or_default();
    if code.trim().chars().count() < 8 || code.trim().eq_ignore_ascii_case("changez-moi") {
        eprintln!("FOURNEAUX_CODE manquant, trop court (8 caractères au moins) ou laissé à « CHANGEZ-MOI ». Arrêt.");
        std::process::exit(2);
    }
    let data_dir = PathBuf::from(std::env::var("FOURNEAUX_DATA").unwrap_or_else(|_| "/data".into()));
    let web = PathBuf::from(std::env::var("FOURNEAUX_WEB").unwrap_or_else(|_| "/app/web".into()));
    let port: u16 = std::env::var("FOURNEAUX_PORT").ok().and_then(|p| p.parse().ok()).unwrap_or(8450);
    let data = Data::load(&data_dir);
    let sessions: HashMap<String, i64> = std::fs::read(data_dir.join("sessions.json")).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default();
    let app = Arc::new(App {
        code_hash: sha(code.trim().as_bytes()),
        data: Mutex::new(data),
        web,
        sessions: Mutex::new(sessions),
        tries: Mutex::new(HashMap::new()),
        version: Version {
            build: std::env::var("AF_BUILD").ok().and_then(|v| v.parse().ok()).unwrap_or(0),
            appli: std::env::var("AF_APPLI").unwrap_or_default(),
            date: std::env::var("AF_DATE").unwrap_or_default(),
            next: AtomicI64::new(0),
        },
    });
    watch_github(app.clone());
    let server = Arc::new(tiny_http::Server::http(("0.0.0.0", port)).expect("port indisponible"));
    println!("Aux Fourneaux : site sur le port {port}, données dans {}", data_dir.display());
    let mut workers = Vec::new();
    for _ in 0..4 {
        let (s, a) = (server.clone(), app.clone());
        workers.push(std::thread::spawn(move || loop {
            match s.recv() {
                Ok(rq) => serve(&a, rq),
                Err(_) => break,
            }
        }));
    }
    for w in workers {
        let _ = w.join();
    }
}
