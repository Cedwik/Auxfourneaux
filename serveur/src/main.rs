//! Aux Fourneaux : serveur du site (à installer sur le Zima, joint par Tailscale).
//!
//! Variables d'environnement :
//! - FOURNEAUX_CODE (obligatoire, 8 caractères au moins) : code d'accès du site.
//! - FOURNEAUX_DATA (défaut /data), FOURNEAUX_WEB (défaut /app/web), FOURNEAUX_PORT (défaut 8450).
//! - AF_BUILD, AF_APPLI, AF_DATE : numéro de construction, version de l'appli, date (fournis par GitHub Actions).

mod accounts;
mod api;
mod backup;
mod fetch;
mod ideas;
mod minuteurs;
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
    appli_code: i64,
    date: String,
    next: AtomicI64,
}

/// Session : date de création et compte (vide = entrée par le code d'accès, donc propriétaire).
#[derive(Clone, serde::Serialize, serde::Deserialize)]
struct Session {
    c: i64,
    #[serde(default)]
    a: String,
    /// empreinte du code d'accès en vigueur à l'ouverture : changer le code ferme les sessions ouvertes par code
    #[serde(default)]
    k: String,
}

/// Qui fait la requête (relu à chaque requête : un compte retiré ou rétrogradé l'est tout de suite).
#[derive(Clone)]
pub struct Who {
    pub account: Option<accounts::Account>,
    pub role: String,
    pub phone: bool,
}

struct App {
    code_hash: [u8; 32],
    /// empreinte courte du code d'accès (jamais le code lui-même), notée dans les sessions
    code_fp: String,
    /// cuisine principale : propriétaire (code, compte propriétaire) et appli du téléphone
    data: Arc<Mutex<Data>>,
    /// cuisines des autres comptes, chargées à la demande (dossier cuisines/<id du compte>)
    kitchens: Mutex<HashMap<String, Arc<Mutex<Data>>>>,
    data_dir: PathBuf,
    accounts: Mutex<accounts::Accounts>,
    web: PathBuf,
    sessions: Mutex<HashMap<String, Session>>, // empreinte SHA-256 du jeton → session
    tries: Mutex<HashMap<IpAddr, (u32, Instant)>>,
    version: Version,
}

const MAIN: &str = "principale";

/// Cuisine de la personne : la principale pour le propriétaire (et le téléphone), la sienne pour les autres.
fn kitchen_of(who: &Who) -> String {
    match &who.account {
        Some(a) if who.role != accounts::OWNER => a.id.clone(),
        _ => MAIN.to_string(),
    }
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

    fn save_sessions(&self, s: &HashMap<String, Session>) {
        if let Ok(b) = serde_json::to_vec(s) {
            let _ = store::write_atomic(&self.sessions_file(), &b);
        }
    }

    fn new_session(&self, account: &str) -> String {
        let mut raw = [0u8; 32];
        getrandom::getrandom(&mut raw).expect("générateur aléatoire indisponible");
        let token = hex(&raw);
        let mut s = lock(&self.sessions);
        let now = api::now_ms();
        s.retain(|_, t| now - t.c < SESSION_DAYS * 86_400_000);
        s.insert(hex(&sha(token.as_bytes())), Session { c: now, a: account.into(), k: self.code_fp.clone() });
        self.save_sessions(&s);
        token
    }

    fn session(&self, token: &str) -> Option<Session> {
        if token.len() != 64 {
            return None;
        }
        let s = lock(&self.sessions);
        s.get(&hex(&sha(token.as_bytes()))).filter(|t| api::now_ms() - t.c < SESSION_DAYS * 86_400_000).cloned()
    }

    /// Relie la session en cours à un compte (le propriétaire entré par le code qui crée son compte).
    fn bind_session(&self, token: &str, account: &str) {
        let mut s = lock(&self.sessions);
        if let Some(x) = s.get_mut(&hex(&sha(token.as_bytes()))) {
            x.a = account.into();
        }
        self.save_sessions(&s);
    }

    /// Ferme toutes les sessions sauf celle en cours (comptes compris).
    fn end_all_sessions(&self, keep: &str) -> usize {
        let keep = hex(&sha(keep.as_bytes()));
        let mut s = lock(&self.sessions);
        let before = s.len();
        s.retain(|k, _| *k == keep);
        let n = before - s.len();
        self.save_sessions(&s);
        n
    }

    /// Ferme les sessions d'un compte, sauf éventuellement celle en cours.
    fn end_sessions_of(&self, account: &str, keep: &str) {
        let keep = hex(&sha(keep.as_bytes()));
        let mut s = lock(&self.sessions);
        s.retain(|k, v| v.a != account || *k == keep);
        self.save_sessions(&s);
    }

    fn who(&self, token: &str, phone: bool) -> Option<Who> {
        if phone {
            return Some(Who { account: None, role: accounts::OWNER.into(), phone: true });
        }
        let sess = self.session(token)?;
        if sess.a.is_empty() {
            // session ouverte avec le code : valable seulement tant que le code n'a pas changé
            if sess.k != self.code_fp {
                return None;
            }
            return Some(Who { account: None, role: accounts::OWNER.into(), phone: false });
        }
        let acc = lock(&self.accounts).get(&sess.a).cloned()?; // compte retiré : session morte
        Some(Who { role: acc.role.clone(), account: Some(acc), phone: false })
    }

    fn end_session(&self, token: &str) {
        let mut s = lock(&self.sessions);
        s.remove(&hex(&sha(token.as_bytes())));
        self.save_sessions(&s);
    }

    /// La cuisine d'un identifiant (« principale » ou id d'un compte existant).
    fn kitchen(&self, id: &str) -> Option<Arc<Mutex<Data>>> {
        if id == MAIN {
            return Some(self.data.clone());
        }
        if id.is_empty() || !id.chars().all(|c| c.is_ascii_hexdigit()) || lock(&self.accounts).get(id).is_none() {
            return None;
        }
        let mut k = lock(&self.kitchens);
        Some(k.entry(id.to_string()).or_insert_with(|| Arc::new(Mutex::new(Data::load(&self.data_dir.join("cuisines").join(id))))).clone())
    }

    /// Efface la cuisine d'un compte supprimé.
    fn drop_kitchen(&self, id: &str) {
        if id.is_empty() || id == MAIN || !id.chars().all(|c| c.is_ascii_hexdigit()) {
            return;
        }
        lock(&self.kitchens).remove(id);
        let _ = std::fs::remove_dir_all(self.data_dir.join("cuisines").join(id));
        lock(&self.accounts).set_shared(id, false);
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

fn photo(kitchen: &Mutex<Data>, name: &str) -> Resp {
    if !safe_name(name) {
        return Resp::err(404, "Introuvable.");
    }
    let path = lock(kitchen).photo_path(name);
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

fn etat(app: &App, who: Option<&Who>) -> Value {
    let v = &app.version;
    json!({
        "connecte": who.is_some(),
        "version": v.build,
        "appli": v.appli,
        "appliCode": v.appli_code,
        "maj": v.date,
        "suivante": v.next.load(Ordering::Relaxed)
    })
}

fn me(who: &Who, app: &App) -> Value {
    let owner_account = lock(&app.accounts).owners() > 0;
    match &who.account {
        Some(a) => json!({ "id": a.id, "name": a.name, "role": a.role, "photo": a.photo, "account": true }),
        None => {
            let photo = lock(&app.accounts).photo_path(CODE_PHOTO).exists();
            json!({ "id": CODE_PHOTO, "name": "Propriétaire", "role": who.role, "photo": photo, "account": false, "ownerAccountExists": owner_account })
        }
    }
}

/// Photo du propriétaire entré par le code (les id de comptes sont en hexadécimal, pas de collision possible).
const CODE_PHOTO: &str = "code";

fn body_limit(path: &str) -> u64 {
    if path == "/api/sauvegarde" {
        210 * 1024 * 1024
    } else if path == "/api/synchro" {
        30 * 1024 * 1024
    } else if path.starts_with("/api/photo/") || path.starts_with("/api/photo-fichier/") || path == "/api/moi/photo" {
        fetch::IMAGE_MAX + 1
    } else {
        2 * 1024 * 1024
    }
}

fn session_cookie(r: &mut Resp, token: &str) {
    r.extra.push(("Set-Cookie".into(), format!("{COOKIE}={token}; Path=/; HttpOnly; SameSite=Strict; Max-Age={}", SESSION_DAYS * 86400)));
}

fn field(v: &Value, k: &str) -> String {
    v.get(k).and_then(|x| x.as_str()).unwrap_or("").to_string()
}

/// Adresses du compte (connecté). None si l'adresse n'est pas l'une d'elles.
fn account_route(app: &App, who: &Who, token: &str, method: &str, path: &str, body: &[u8]) -> Option<Resp> {
    let v: Value = serde_json::from_slice(body).unwrap_or(json!({}));
    let now = api::now_ms();
    let owner = who.role == accounts::OWNER;
    let my_id = who.account.as_ref().map(|a| a.id.clone()).unwrap_or_default();
    Some(match (method, path) {
        ("GET", "/api/moi") => Resp::ok(me(who, app)),
        // le propriétaire ferme toutes les autres sessions (navigateurs et appli connectés par compte)
        ("POST", "/api/sessions/fermer") => {
            if !owner {
                return Some(Resp::err(403, "Réservé au propriétaire."));
            }
            let n = app.end_all_sessions(token);
            Resp::ok(json!({ "fermees": n }))
        }
        // le propriétaire entré par le code crée son compte (nom + mot de passe)
        ("POST", "/api/moi/creer") => {
            if who.account.is_some() || who.phone || !owner {
                return Some(Resp::err(400, "Vous avez déjà un compte."));
            }
            let mut acc = lock(&app.accounts);
            match acc.create(&field(&v, "nom"), &field(&v, "mdp"), accounts::OWNER, now) {
                Ok(a) => {
                    drop(acc);
                    app.bind_session(token, &a.id);
                    Resp::ok(json!({ "ok": true }))
                }
                Err(e) => Resp::err(400, e),
            }
        }
        ("PUT", "/api/moi") => {
            let Some(a) = &who.account else { return Some(Resp::err(400, "Créez d'abord votre compte.")) };
            let mut acc = lock(&app.accounts);
            let new_name = field(&v, "nom");
            let new_pw = field(&v, "mdp");
            if !new_pw.is_empty() && !accounts::check_password(&field(&v, "actuel"), &a.hash) {
                return Some(Resp::err(400, "Mot de passe actuel incorrect."));
            }
            if !new_name.is_empty() {
                let n = match accounts::clean_name(&new_name) {
                    Ok(n) => n,
                    Err(e) => return Some(Resp::err(400, e)),
                };
                if acc.by_name(&n).is_some_and(|x| x.id != a.id) {
                    return Some(Resp::err(400, "Ce nom est déjà pris."));
                }
                if let Some(x) = acc.list.iter_mut().find(|x| x.id == a.id) {
                    x.name = n;
                }
            }
            if !new_pw.is_empty() {
                if let Err(e) = accounts::check_new_password(&new_pw) {
                    return Some(Resp::err(400, e));
                }
                if let Some(x) = acc.list.iter_mut().find(|x| x.id == a.id) {
                    x.hash = accounts::hash_password(&new_pw);
                }
            }
            acc.save();
            drop(acc);
            if !new_pw.is_empty() {
                app.end_sessions_of(&a.id, token); // les autres appareils devront se reconnecter
            }
            Resp::ok(me(&app.who(token, false).unwrap_or(who.clone()), app))
        }
        ("DELETE", "/api/moi") => {
            let Some(a) = &who.account else { return Some(Resp::err(400, "Pas de compte à supprimer.")) };
            let mut acc = lock(&app.accounts);
            if !accounts::check_password(&field(&v, "mdp"), &a.hash) {
                return Some(Resp::err(400, "Mot de passe incorrect."));
            }
            if a.role == accounts::OWNER && acc.owners() <= 1 && acc.list.len() > 1 {
                return Some(Resp::err(400, "Vous êtes le seul propriétaire : donnez d'abord ce rôle à quelqu'un d'autre."));
            }
            let _ = std::fs::remove_file(acc.photo_path(&a.id));
            acc.list.retain(|x| x.id != a.id);
            acc.save();
            drop(acc);
            app.end_sessions_of(&a.id, "");
            app.drop_kitchen(&a.id);
            let mut r = Resp::ok(json!({ "ok": true }));
            r.extra.push(("Set-Cookie".into(), format!("{COOKIE}=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0")));
            r
        }
        ("PUT", "/api/moi/photo") => {
            let id = match &who.account {
                Some(a) => a.id.clone(),
                None if who.role == accounts::OWNER => CODE_PHOTO.to_string(),
                None => return Some(Resp::err(403, "Action réservée au propriétaire.")),
            };
            if fetch::image_ext(body).is_none() || body.len() as u64 > fetch::IMAGE_MAX {
                return Some(Resp::err(400, "Ce fichier n'est pas une photo (JPEG, PNG, WebP ou GIF, 8 Mo au plus)."));
            }
            let mut acc = lock(&app.accounts);
            if std::fs::write(acc.photo_path(&id), body).is_err() {
                return Some(Resp::err(500, "Enregistrement impossible."));
            }
            if let Some(x) = acc.list.iter_mut().find(|x| x.id == id) {
                x.photo = true;
            }
            acc.save();
            drop(acc);
            Resp::ok(me(&app.who(token, false).unwrap_or(who.clone()), app))
        }
        ("DELETE", "/api/moi/photo") => {
            let id = match &who.account {
                Some(a) => a.id.clone(),
                None if who.role == accounts::OWNER => CODE_PHOTO.to_string(),
                None => return Some(Resp::err(403, "Action réservée au propriétaire.")),
            };
            let mut acc = lock(&app.accounts);
            let _ = std::fs::remove_file(acc.photo_path(&id));
            if let Some(x) = acc.list.iter_mut().find(|x| x.id == id) {
                x.photo = false;
            }
            acc.save();
            drop(acc);
            Resp::ok(me(&app.who(token, false).unwrap_or(who.clone()), app))
        }
        (_, p) if p == "/api/comptes" || p.starts_with("/api/comptes/") || p == "/api/invitations" || p.starts_with("/api/invitations/") => {
            if !owner {
                return Some(Resp::err(403, "Réservé au propriétaire."));
            }
            let mut acc = lock(&app.accounts);
            let id = p.rsplit('/').next().unwrap_or("").to_string();
            match (method, p.starts_with("/api/comptes")) {
                ("GET", true) => Resp::ok(json!({ "comptes": acc.list.iter().map(|a| json!({"id": a.id, "name": a.name, "role": a.role, "photo": a.photo, "created": a.created, "moi": a.id == my_id})).collect::<Vec<_>>() })),
                ("PUT", true) => {
                    let role = field(&v, "role");
                    if !accounts::valid_role(&role) {
                        return Some(Resp::err(400, "Rôle inconnu."));
                    }
                    let Some(cur) = acc.get(&id).cloned() else { return Some(Resp::err(404, "Compte introuvable.")) };
                    if cur.role == accounts::OWNER && role != accounts::OWNER && acc.owners() <= 1 {
                        return Some(Resp::err(400, "Il faut garder au moins un propriétaire."));
                    }
                    if let Some(x) = acc.list.iter_mut().find(|x| x.id == id) {
                        x.role = role;
                    }
                    acc.save();
                    Resp::ok(json!({ "ok": true }))
                }
                ("DELETE", true) => {
                    if id == my_id {
                        return Some(Resp::err(400, "Pour supprimer votre propre compte, passez par « Supprimer mon compte »."));
                    }
                    let Some(cur) = acc.get(&id).cloned() else { return Some(Resp::err(404, "Compte introuvable.")) };
                    if cur.role == accounts::OWNER && acc.owners() <= 1 {
                        return Some(Resp::err(400, "Il faut garder au moins un propriétaire."));
                    }
                    let _ = std::fs::remove_file(acc.photo_path(&id));
                    acc.list.retain(|x| x.id != id);
                    acc.save();
                    drop(acc);
                    app.end_sessions_of(&id, "");
                    app.drop_kitchen(&id);
                    Resp::ok(json!({ "ok": true }))
                }
                ("GET", false) => {
                    acc.invites.retain(|i| i.expires > now);
                    Resp::ok(json!({ "invitations": acc.invites.iter().map(|i| json!({"id": &i.hash[..16], "role": i.role, "expires": i.expires})).collect::<Vec<_>>() }))
                }
                ("POST", false) => match acc.invite(&field(&v, "role"), now) {
                    Ok(t) => Resp::ok(json!({ "jeton": t })),
                    Err(e) => Resp::err(400, e),
                },
                ("DELETE", false) => {
                    acc.invites.retain(|i| !i.hash.starts_with(&id) || id.len() != 16);
                    acc.save();
                    Resp::ok(json!({ "ok": true }))
                }
                _ => Resp::err(404, "Adresse inconnue."),
            }
        }
        ("GET", p) if p.starts_with("/api/photo-compte/") => {
            let id = &p[18..];
            let acc = lock(&app.accounts);
            if id != CODE_PHOTO && acc.get(id).is_none() {
                return Some(Resp::err(404, "Introuvable."));
            }
            match std::fs::read(acc.photo_path(id)) {
                Ok(b) => {
                    let ct = match fetch::image_ext(&b) {
                        Some("png") => "image/png",
                        Some("webp") => "image/webp",
                        Some("gif") => "image/gif",
                        Some(_) => "image/jpeg",
                        None => return Some(Resp::err(404, "Introuvable.")),
                    };
                    Resp { status: 200, ctype: ct, body: b, extra: vec![] }
                }
                Err(_) => Resp::err(404, "Introuvable."),
            }
        }
        _ => return None,
    })
}

fn serve(app: &App, mut rq: tiny_http::Request) {
    let method = rq.method().as_str().to_string();
    let full = rq.url().to_string();
    let (path, query) = full.split_once('?').unwrap_or((&full, ""));
    let path = path.to_string();
    let query = query.to_string();
    let ip = rq.remote_addr().map(|a| a.ip()).unwrap_or(IpAddr::from([0, 0, 0, 0]));

    let token = cookie(&rq, COOKIE).unwrap_or_default();
    // Le téléphone s'identifie par le code dans un en-tête.
    let phone_code = header(&rq, "X-Fourneaux-Code").map(|c| c.to_string());
    if phone_code.is_some() && app.locked_out(ip) {
        return send(rq, Resp::err(429, "Trop d'essais. Réessayez dans 15 minutes."));
    }
    let phone = phone_code.as_deref().map(|c| same(&sha(c.trim().as_bytes()), &app.code_hash)).unwrap_or(false);
    if phone_code.is_some() && !phone {
        app.failed(ip); // un mauvais code par l'en-tête compte comme un mauvais code à la connexion
    }
    let who = app.who(&token, phone);

    // Fichiers du site (sans données)
    if method == "GET" && !path.starts_with("/api/") && !path.starts_with("/photos/") && !path.starts_with("/telecharger/") {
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
    let now = api::now_ms();

    match (method.as_str(), path.as_str()) {
        ("GET", "/api/etat") => return send(rq, Resp::ok(etat(app, who.as_ref()))),
        ("POST", "/api/connexion") => {
            if app.locked_out(ip) {
                return send(rq, Resp::err(429, "Trop d'essais. Réessayez dans 15 minutes."));
            }
            // pas de connexion déclenchée depuis un autre site : en-tête que seuls notre site et l'appli envoient
            if header(&rq, "X-Fourneaux").is_none() {
                return send(rq, Resp::err(403, "Requête refusée."));
            }
            let v = serde_json::from_slice::<Value>(&body).unwrap_or(json!({}));
            let code = field(&v, "code");
            let account = if !code.is_empty() {
                same(&sha(code.trim().as_bytes()), &app.code_hash).then(String::new)
            } else {
                let acc = lock(&app.accounts);
                acc.login(&field(&v, "nom"), &field(&v, "mdp")).map(|a| a.id)
            };
            let Some(account) = account else {
                app.failed(ip);
                std::thread::sleep(Duration::from_millis(600));
                return send(rq, Resp::err(401, if code.is_empty() { "Nom ou mot de passe incorrect." } else { "Code incorrect." }));
            };
            lock(&app.tries).remove(&ip);
            let t = app.new_session(&account);
            let mut r = Resp::ok(json!({ "ok": true }));
            session_cookie(&mut r, &t);
            return send(rq, r);
        }
        ("POST", "/api/deconnexion") => {
            app.end_session(&token);
            let mut r = Resp::ok(json!({ "ok": true }));
            r.extra.push(("Set-Cookie".into(), format!("{COOKIE}=; Path=/; HttpOnly; SameSite=Strict; Max-Age=0")));
            return send(rq, r);
        }
        // Invitation : vérifier le lien, puis créer son compte (sans être connecté)
        ("GET", "/api/invitation") => {
            let t = api::url_decode(query.split('&').find_map(|kv| kv.strip_prefix("jeton=")).unwrap_or(""));
            let acc = lock(&app.accounts);
            return send(rq, match acc.find_invite(&t, now) {
                Some(i) => Resp::ok(json!({ "valide": true, "role": i.role })),
                None => Resp::err(404, "Invitation inconnue, déjà utilisée ou expirée."),
            });
        }
        ("POST", "/api/inscription") => {
            if app.locked_out(ip) {
                return send(rq, Resp::err(429, "Trop d'essais. Réessayez dans 15 minutes."));
            }
            if header(&rq, "X-Fourneaux").is_none() {
                return send(rq, Resp::err(403, "Requête refusée."));
            }
            let v = serde_json::from_slice::<Value>(&body).unwrap_or(json!({}));
            let mut acc = lock(&app.accounts);
            let res = acc.join(&field(&v, "jeton"), &field(&v, "nom"), &field(&v, "mdp"), now);
            drop(acc);
            return send(rq, match res {
                Ok(a) => {
                    let t = app.new_session(&a.id);
                    let mut r = Resp::ok(json!({ "ok": true }));
                    session_cookie(&mut r, &t);
                    r
                }
                Err(e) => {
                    if e.starts_with("Invitation") {
                        app.failed(ip); // on ne devine pas un jeton à l'aveugle
                    }
                    Resp::err(400, e)
                }
            });
        }
        _ => {}
    }

    let Some(who) = who else {
        return send(rq, Resp::err(401, "Connexion nécessaire."));
    };
    // Protection contre les requêtes venues d'un autre site : un en-tête que seul notre script envoie.
    if method != "GET" && !phone && header(&rq, "X-Fourneaux").is_none() {
        return send(rq, Resp::err(403, "Requête refusée."));
    }
    let mine = kitchen_of(&who);
    if method == "GET" && path.starts_with("/photos/") {
        // photo d'une autre cuisine : seulement si elle est partagée
        let k = query.split('&').find_map(|kv| kv.strip_prefix("cuisine=")).unwrap_or(&mine).to_string();
        let ok = k == mine || lock(&app.accounts).is_shared(&k);
        return send(rq, match app.kitchen(&k).filter(|_| ok) {
            Some(kit) => photo(&kit, &path[8..]),
            None => Resp::err(404, "Introuvable."),
        });
    }
    if method == "GET" && path == "/telecharger/Aux-Fourneaux.apk" {
        return send(rq, apk(app));
    }
    if let Some(r) = account_route(app, &who, &token, &method, &path, &body) {
        return send(rq, r);
    }
    if let Some(r) = kitchen_route(app, &who, &mine, &method, &path, &body) {
        return send(rq, r);
    }
    if !path.starts_with("/api/") {
        return send(rq, Resp::err(404, "Introuvable."));
    }
    // Un compte « peut seulement regarder » ne modifie rien (le choix du thème de l'appareil reste local au navigateur).
    // (le tirage au sort ne modifie rien : permis)
    if who.role == accounts::READER && method != "GET" && path != "/api/plats/tirage" {
        return send(rq, Resp::err(403, "Votre compte peut seulement regarder."));
    }
    let req = Req { method: &method, path: &path, query: &query, body: &body };
    let Some(kitchen) = app.kitchen(&mine) else {
        return send(rq, Resp::err(401, "Connexion nécessaire."));
    };
    send(rq, api::handle(&req, &kitchen));
}

/// Nom affiché d'une cuisine.
fn kitchen_name(acc: &accounts::Accounts, id: &str) -> String {
    if id == MAIN {
        return acc.list.iter().find(|a| a.role == accounts::OWNER).map(|a| a.name.clone()).unwrap_or_else(|| "Propriétaire".into());
    }
    acc.get(id).map(|a| a.name.clone()).unwrap_or_default()
}

/// Photo de profil du titulaire d'une cuisine (id pour /api/photo-compte/, vide si aucune).
fn kitchen_photo(acc: &accounts::Accounts, id: &str) -> String {
    if id == MAIN {
        if let Some(a) = acc.list.iter().find(|a| a.role == accounts::OWNER && a.photo) {
            return a.id.clone();
        }
        return if acc.photo_path(CODE_PHOTO).exists() { CODE_PHOTO.into() } else { String::new() };
    }
    acc.get(id).filter(|a| a.photo).map(|a| a.id.clone()).unwrap_or_default()
}

/// Cuisines partagées : liste, partage de la sienne, lecture et copie d'une recette.
fn kitchen_route(app: &App, who: &Who, mine: &str, method: &str, path: &str, body: &[u8]) -> Option<Resp> {
    if path == "/api/cuisines" && method == "GET" {
        let acc = lock(&app.accounts);
        let mut ids: Vec<String> = vec![MAIN.to_string()];
        ids.extend(acc.list.iter().filter(|a| a.role != accounts::OWNER).map(|a| a.id.clone()));
        let list: Vec<Value> = ids
            .iter()
            .filter(|k| k.as_str() != mine && acc.is_shared(k))
            .map(|k| json!({ "id": k, "nom": kitchen_name(&acc, k), "photo": kitchen_photo(&acc, k) }))
            .collect();
        return Some(Resp::ok(json!({ "moi": mine, "partagee": acc.is_shared(mine), "cuisines": list })));
    }
    if path == "/api/cuisine/partage" && method == "PUT" {
        if who.role == accounts::READER {
            return Some(Resp::err(403, "Votre compte peut seulement regarder."));
        }
        let v: Value = serde_json::from_slice(body).unwrap_or(json!({}));
        let Some(on) = v.get("partage").and_then(|x| x.as_bool()) else { return Some(Resp::err(400, "Réponse attendue : oui ou non.")) };
        lock(&app.accounts).set_shared(mine, on);
        return Some(Resp::ok(json!({ "partagee": on })));
    }
    let rest = path.strip_prefix("/api/cuisine/")?;
    let (k, action) = rest.split_once('/')?;
    if k == mine || !lock(&app.accounts).is_shared(k) {
        return Some(Resp::err(404, "Cuisine introuvable ou pas partagée."));
    }
    let Some(src) = app.kitchen(k) else { return Some(Resp::err(404, "Cuisine introuvable ou pas partagée.")) };
    Some(match (method, action) {
        // seulement les recettes : ni courses, ni journal, ni réglages
        ("GET", "recettes") => {
            let all = api::everything(&lock(&src));
            let nom = kitchen_name(&lock(&app.accounts), k);
            Resp::ok(json!({ "id": k, "nom": nom, "recettes": all["recipes"] }))
        }
        ("POST", "copier") => {
            if who.role == accounts::READER {
                return Some(Resp::err(403, "Votre compte peut seulement regarder."));
            }
            let v: Value = serde_json::from_slice(body).unwrap_or(json!({}));
            let Some(rid) = v.get("id").and_then(|x| x.as_i64()) else { return Some(Resp::err(400, "Recette attendue.")) };
            let Some(dst) = app.kitchen(mine) else { return Some(Resp::err(401, "Connexion nécessaire.")) };
            // copie d'abord la recette source, puis écrit chez soi (un seul verrou à la fois)
            let snapshot = {
                let g = lock(&src);
                g.recipes.iter().find(|r| r.id == rid).cloned().map(|r| (r, g.dir().to_path_buf()))
            };
            let Some((r, src_dir)) = snapshot else { return Some(Resp::err(404, "Recette introuvable.")) };
            let mut d = lock(&dst);
            match api::copy_recipe(r, &src_dir, &mut d) {
                Ok(r) => Resp::ok(json!({ "id": r.id, "name": r.name })),
                Err(e) => e,
            }
        }
        _ => Resp::err(404, "Adresse inconnue."),
    })
}

/// L'appli Android du moment (copiée dans l'image par GitHub Actions), pour la mise à jour automatique.
fn apk(app: &App) -> Resp {
    let path = std::env::var("FOURNEAUX_APK").unwrap_or_else(|_| "/app/apk/Aux-Fourneaux.apk".into());
    match std::fs::read(path) {
        Ok(b) => Resp {
            status: 200,
            ctype: "application/vnd.android.package-archive",
            body: b,
            extra: vec![("Content-Disposition".into(), format!("attachment; filename=\"Aux-Fourneaux-{}.apk\"", html_attr(&app.version.appli)))],
        },
        Err(_) => Resp::err(404, "Pas d'appli sur ce serveur."),
    }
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
    let data = Arc::new(Mutex::new(Data::load(&data_dir)));
    // anciennes sessions (date seule) lues comme des sessions du propriétaire
    let sessions: HashMap<String, Session> = std::fs::read(data_dir.join("sessions.json"))
        .ok()
        .and_then(|b| serde_json::from_slice::<HashMap<String, Value>>(&b).ok())
        .map(|m| {
            m.into_iter()
                .filter_map(|(k, v)| match v {
                    Value::Number(n) => Some((k, Session { c: n.as_i64()?, a: String::new(), k: String::new() })),
                    other => serde_json::from_value(other).ok().map(|s| (k, s)),
                })
                .collect()
        })
        .unwrap_or_default();
    let accounts = accounts::Accounts::load(&data_dir);
    let app = Arc::new(App {
        code_hash: sha(code.trim().as_bytes()),
        code_fp: hex(&sha(&sha(code.trim().as_bytes())))[..16].to_string(),
        data,
        kitchens: Mutex::new(HashMap::new()),
        data_dir: data_dir.clone(),
        accounts: Mutex::new(accounts),
        web,
        sessions: Mutex::new(sessions),
        tries: Mutex::new(HashMap::new()),
        version: Version {
            build: std::env::var("AF_BUILD").ok().and_then(|v| v.parse().ok()).unwrap_or(0),
            appli: std::env::var("AF_APPLI").unwrap_or_default(),
            appli_code: std::env::var("AF_APPLI_CODE").ok().and_then(|v| v.parse().ok()).unwrap_or(0),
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
                // une erreur imprévue sur une requête ne doit pas arrêter le serveur
                Ok(rq) => {
                    if std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| serve(&a, rq))).is_err() {
                        eprintln!("Requête interrompue par une erreur interne.");
                    }
                }
                Err(_) => break,
            }
        }));
    }
    for w in workers {
        let _ = w.join();
    }
}
