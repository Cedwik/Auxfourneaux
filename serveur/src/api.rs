//! Adresses /api/… du site (une fois connecté). Chaque donnée qui arrive est vérifiée et bornée.

use crate::backup;
use crate::fetch;
use crate::ideas::{self, Rng};
use crate::parser::{self, Draft};
use crate::qty::{self, Ing};
use crate::reference;
use crate::store::{merge_settings, Cooking, Data, Dish, Entry, Item, Recipe, Week};
use serde_json::{json, Value};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::Mutex;

pub struct Resp {
    pub status: u16,
    pub ctype: &'static str,
    pub body: Vec<u8>,
    pub extra: Vec<(String, String)>,
}

impl Resp {
    pub fn json(status: u16, v: &Value) -> Resp {
        Resp { status, ctype: "application/json; charset=utf-8", body: serde_json::to_vec(v).unwrap_or_default(), extra: vec![] }
    }
    pub fn ok(v: Value) -> Resp {
        Resp::json(200, &v)
    }
    pub fn err(status: u16, msg: &str) -> Resp {
        Resp::json(status, &json!({ "erreur": msg }))
    }
}

pub struct Req<'a> {
    pub method: &'a str,
    pub path: &'a str,
    pub query: &'a str,
    pub body: &'a [u8],
}

impl Req<'_> {
    fn json(&self) -> Result<Value, Resp> {
        serde_json::from_slice(self.body).map_err(|_| Resp::err(400, "Données illisibles."))
    }
    pub fn param(&self, k: &str) -> Option<String> {
        self.query.split('&').find_map(|kv| {
            let (a, b) = kv.split_once('=').unwrap_or((kv, ""));
            (a == k).then(|| url_decode(b))
        })
    }
}

pub fn url_decode(s: &str) -> String {
    let b = s.as_bytes();
    let mut out = Vec::with_capacity(b.len());
    let mut i = 0;
    while i < b.len() {
        match b[i] {
            b'+' => out.push(b' '),
            b'%' if i + 2 < b.len() => {
                // sur les octets : « %aé » ne doit pas couper un caractère en deux
                let hex = std::str::from_utf8(&b[i + 1..i + 3]).ok().and_then(|h| u8::from_str_radix(h, 16).ok());
                if let Some(v) = hex {
                    out.push(v);
                    i += 2;
                } else {
                    out.push(b'%');
                }
            }
            c => out.push(c),
        }
        i += 1;
    }
    String::from_utf8_lossy(&out).into_owned()
}

static SEQ: AtomicU64 = AtomicU64::new(0);

pub fn now_ms() -> i64 {
    std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_millis() as i64).unwrap_or(0)
}

/// Même forme d'identifiant que l'application (millisecondes × 1000 + compteur).
pub fn next_id() -> i64 {
    now_ms() * 1000 + (SEQ.fetch_add(1, Ordering::Relaxed) % 1000) as i64
}

fn cut(s: &str, n: usize) -> String {
    s.trim().chars().filter(|c| !c.is_control() || *c == '\n').take(n).collect()
}

fn s(v: &Value, k: &str, n: usize) -> String {
    cut(v.get(k).and_then(|x| x.as_str()).unwrap_or(""), n)
}

fn i(v: &Value, k: &str) -> i64 {
    v.get(k).and_then(|x| x.as_i64().or_else(|| x.as_f64().map(|f| f as i64))).unwrap_or(0)
}

/// Bornes et nettoyage d'une recette (venue du site ou d'une sauvegarde).
pub fn sanitize_recipe(r: &mut Recipe) {
    r.name = cut(&r.name, 200);
    r.servings = r.servings.clamp(1, 99);
    r.unit = cut(&r.unit, 40);
    if r.unit.is_empty() {
        r.unit = "personnes".into();
    }
    r.notes = cut(&r.notes, 20000);
    r.group = cut(&r.group, 60);
    r.source = cut(&r.source, 2000);
    if !r.source.is_empty() && fetch::check_url(&r.source).is_err() {
        r.source.clear();
    }
    r.video = cut(&r.video, 2000);
    if !r.video.is_empty() && fetch::check_url(&r.video).is_err() {
        r.video.clear();
    }
    r.prep = r.prep.clamp(0, 100_000);
    r.cook = r.cook.clamp(0, 100_000);
    r.rest = r.rest.clamp(0, 100_000);
    r.uses = r.uses.max(0);
    let mut tags: Vec<String> = Vec::new();
    for t in &r.tags {
        let t = cut(&t.replace('#', ""), 40).to_lowercase();
        if !t.is_empty() && !tags.contains(&t) && tags.len() < 20 {
            tags.push(t);
        }
    }
    r.tags = tags;
    r.ings.truncate(300);
    for g in r.ings.iter_mut() {
        g.n = cut(&g.n, 300);
        g.u = cut(&g.u, 30);
        if !g.q.is_finite() || g.q < 0.0 || g.q > 1e7 {
            g.q = 0.0;
        }
    }
    r.ings.retain(|g| !g.n.is_empty());
    r.steps = r.steps.iter().map(|x| cut(x, 4000)).filter(|x| !x.is_empty()).take(300).collect();
    if !r.photo.is_empty() {
        r.photo = backup::photo_file(&r.photo).map(|f| format!("photos/{f}")).unwrap_or_default();
    }
}

fn recipe_from(v: &Value) -> Recipe {
    let mut r = Recipe {
        id: i(v, "id"),
        name: s(v, "name", 200),
        servings: i(v, "servings"),
        unit: s(v, "unit", 40),
        source: s(v, "source", 2000),
        video: s(v, "video", 2000),
        notes: s(v, "notes", 20000),
        prep: i(v, "prep"),
        cook: i(v, "cook"),
        rest: i(v, "rest"),
        group: s(v, "group", 60),
        ..Default::default()
    };
    if let Some(a) = v.get("tags").and_then(|x| x.as_array()) {
        r.tags = a.iter().filter_map(|x| x.as_str().map(String::from)).collect();
    }
    // Les ingrédients arrivent en lignes de texte et sont lus par le serveur, comme dans l'appli.
    if let Some(a) = v.get("lines").and_then(|x| x.as_array()) {
        r.ings = a.iter().filter_map(|x| x.as_str()).filter_map(qty::parse).collect();
    } else if let Some(a) = v.get("ings") {
        r.ings = serde_json::from_value(a.clone()).unwrap_or_default();
    }
    if let Some(a) = v.get("steps").and_then(|x| x.as_array()) {
        r.steps = a.iter().filter_map(|x| x.as_str().map(String::from)).collect();
    }
    if r.servings == 0 {
        r.servings = 4;
    }
    r
}

fn list_json(d: &Data) -> Value {
    Value::Array(
        d.list
            .iter()
            .map(|it| {
                let mut v = serde_json::to_value(it).unwrap_or(Value::Null);
                v["rayon"] = json!(ideas::aisle(&it.n));
                v
            })
            .collect(),
    )
}

/// Durée trouvée dans une étape (sans son numéro), en minutes.
fn step_minutes(step: &str) -> i64 {
    let t = step.trim_start();
    let digits = t.chars().take_while(|c| c.is_ascii_digit()).count();
    let rest = &t[digits..];
    let t = if digits > 0 && (rest.starts_with('.') || rest.starts_with(')')) { &rest[1..] } else { t };
    parser::parse_time(t)
}

/// Recettes avec, en plus, la durée de chaque étape (minuteur du mode cuisine) et le temps estimé.
fn recipes_json(d: &Data) -> Value {
    Value::Array(
        d.recipes
            .iter()
            .map(|r| {
                let mut v = serde_json::to_value(r).unwrap_or(Value::Null);
                let times: Vec<i64> = r.steps.iter().map(|x| step_minutes(x)).collect();
                v["estimate"] = json!(times.iter().sum::<i64>());
                v["stepTimes"] = json!(times);
                v
            })
            .collect(),
    )
}

pub fn everything(d: &Data) -> Value {
    json!({
        "rev": d.rev,
        "recipes": recipes_json(d), "list": list_json(d), "dishes": d.dishes, "cookings": d.cookings,
        "journal": d.journal, "week": d.week, "settings": d.settings, "aisles": ideas::AISLES
    })
}

fn find(d: &mut Data, id: i64) -> Option<&mut Recipe> {
    d.recipes.iter_mut().find(|r| r.id == id)
}

fn add_to_list(d: &mut Data, ings: Vec<Ing>) -> usize {
    let mut n = 0;
    for g in ings {
        if g.n.trim().is_empty() || d.list.len() >= 1000 {
            continue;
        }
        let mut merged = false;
        for it in d.list.iter_mut().filter(|it| !it.done) {
            let mut cur = Ing { q: it.q, u: it.u.clone(), n: it.n.clone() };
            if qty::merge(&mut cur, &g) {
                it.q = cur.q;
                it.u = cur.u;
                merged = true;
                break;
            }
        }
        if !merged {
            d.list.push(Item { id: next_id(), q: g.q, u: g.u, n: cut(&g.n, 300), done: false });
        }
        n += 1;
    }
    d.save_list();
    n
}

/// Télécharge l'image d'une recette importée et l'enregistre ; renvoie « photos/<fichier> ».
fn download_photo(dir: &std::path::Path, url: &str, id: i64) -> Option<String> {
    let f = fetch::get(url, fetch::IMAGE_MAX, "image/*").ok()?;
    let ext = fetch::image_ext(&f.body)?;
    let file = format!("r{id}.{ext}");
    std::fs::write(dir.join("photos").join(&file), &f.body).ok()?;
    Some(format!("photos/{file}"))
}

/// Copie une recette d'une autre cuisine (avec sa photo) ; renvoie la nouvelle recette.
pub fn copy_recipe(mut r: Recipe, src_dir: &std::path::Path, dst: &mut Data) -> Result<Recipe, Resp> {
    if dst.recipes.len() >= 5000 {
        return Err(Resp::err(400, "Trop de recettes."));
    }
    r.id = next_id();
    r.fav = false;
    r.last_used = 0;
    r.uses = 0;
    let old = std::mem::take(&mut r.photo);
    if let Some(f) = backup::photo_file(&old) {
        if let Ok(b) = std::fs::read(src_dir.join("photos").join(&f)) {
            if let Some(ext) = fetch::image_ext(&b) {
                let file = format!("r{}.{ext}", r.id);
                if std::fs::write(dst.photo_path(&file), &b).is_ok() {
                    r.photo = format!("photos/{file}");
                }
            }
        }
    }
    dst.recipes.push(r.clone());
    dst.save_recipes();
    Ok(r)
}

fn remove_photo(d: &Data, photo: &str) {
    if let Some(f) = backup::photo_file(photo) {
        if !d.recipes.iter().any(|r| r.photo == photo) {
            let _ = std::fs::remove_file(d.photo_path(&f));
        }
    }
}

fn seg(path: &str, n: usize) -> Option<&str> {
    path.split('/').nth(n)
}

fn id_at(path: &str, n: usize) -> Option<i64> {
    seg(path, n)?.parse().ok()
}

pub fn handle(req: &Req, data: &Mutex<Data>) -> Resp {
    match route(req, data) {
        Ok(r) => r,
        Err(r) => r,
    }
}

fn lock(data: &Mutex<Data>) -> std::sync::MutexGuard<'_, Data> {
    data.lock().unwrap_or_else(|p| p.into_inner())
}

fn route(req: &Req, data: &Mutex<Data>) -> Result<Resp, Resp> {
    let p = req.path;
    let m = req.method;
    // /api/<a>/<b>/<c> → segments 2, 3, 4
    let a = seg(p, 2).unwrap_or("");
    let b = seg(p, 3);
    let c = seg(p, 4);
    Ok(match (m, a, b, c) {
        ("GET", "tout", None, _) => Resp::ok(everything(&lock(data))),
        ("GET", "rev", None, _) => Resp::ok(json!({ "rev": lock(data).rev })),
        // minuteurs en cours, partagés entre le casque, le téléphone et le site
        ("GET", "minuteurs", None, _) => {
            let now = now_ms();
            let mut d = lock(data);
            if crate::minuteurs::oublier(&mut d.timers, now) {
                d.save_timers();
            }
            let list: Vec<Value> = d.timers.iter().map(|t| crate::minuteurs::vue(t, now)).collect();
            Resp::ok(json!({ "maintenant": now, "minuteurs": list }))
        }
        ("POST", "minuteurs", Some(id), None) => {
            let v = req.json()?;
            let now = now_ms();
            let mut d = lock(data);
            crate::minuteurs::oublier(&mut d.timers, now);
            d.timers_gone.retain(|_, t| now - *t < crate::minuteurs::OUBLI_ARRET_MS);
            // arrêté sur un autre appareil : 410, l'appareil en retard le ferme au lieu de le recréer
            if d.timers_gone.contains_key(id) {
                return Err(Resp::err(410, "Ce minuteur a été arrêté sur un autre appareil."));
            }
            let ancien = d.timers.iter().find(|t| t.id == id).map(|t| t.maj);
            if ancien.is_none() && d.timers.len() >= crate::minuteurs::MAX {
                return Err(Resp::err(400, "Trop de minuteurs en même temps."));
            }
            let t = crate::minuteurs::recu(id, &v, now, ancien.unwrap_or(0)).map_err(|e| Resp::err(400, &e))?;
            let vue = crate::minuteurs::vue(&t, now);
            match d.timers.iter_mut().find(|x| x.id == id) {
                Some(x) => *x = t,
                None => d.timers.push(t),
            }
            d.save_timers();
            Resp::ok(vue)
        }
        ("DELETE", "minuteurs", Some(id), None) => {
            if !crate::minuteurs::id_valide(id) {
                return Err(Resp::err(400, "Identifiant de minuteur incorrect."));
            }
            let mut d = lock(data);
            let now = now_ms();
            d.timers_gone.retain(|_, t| now - *t < crate::minuteurs::OUBLI_ARRET_MS);
            if d.timers_gone.len() < 1000 {
                d.timers_gone.insert(id.to_string(), now);
            }
            d.timers.retain(|t| t.id != id);
            d.save_timers();
            Resp::ok(json!({ "ok": true }))
        }
        ("GET", "reference", None, _) => Resp::ok(reference::all()),
        ("GET", "convertir", None, _) => {
            let v: f64 = req.param("v").and_then(|x| x.replace(',', ".").parse().ok()).filter(|x: &f64| x.is_finite()).unwrap_or(0.0);
            let u: usize = req.param("u").and_then(|x| x.parse().ok()).unwrap_or(0).min(reference::UNITS.len() - 1);
            let k: usize = req.param("k").and_then(|x| x.parse().ok()).unwrap_or(0);
            Resp::ok(json!({ "text": reference::convert(v, u, k) }))
        }

        // ---------- Recettes ----------
        ("PUT", "recette", None, _) => {
            let v = req.json()?;
            let mut r = recipe_from(&v);
            let photo_url = s(&v, "photoUrl", 2000);
            let dir = lock(data).dir().to_path_buf();
            let new = r.id == 0;
            if new {
                r.id = next_id();
            }
            // l'image est téléchargée avant de prendre le verrou (le site reste utilisable pendant ce temps)
            let downloaded = if photo_url.is_empty() { None } else { download_photo(&dir, &photo_url, r.id) };
            let mut d = lock(data);
            if let Some(old) = d.recipes.iter().find(|x| x.id == r.id).cloned() {
                r.fav = old.fav;
                r.last_used = old.last_used;
                r.uses = old.uses;
                r.photo = old.photo;
            } else if !new {
                return Err(Resp::err(404, "Recette introuvable."));
            }
            if let Some(ph) = downloaded {
                r.photo = ph;
            }
            sanitize_recipe(&mut r);
            if r.name.is_empty() {
                return Err(Resp::err(400, "Donnez un nom à la recette."));
            }
            let pos = d.recipes.iter().position(|x| x.id == r.id);
            match pos {
                Some(i) => d.recipes[i] = r.clone(),
                None => d.recipes.insert(0, r.clone()),
            }
            d.save_recipes();
            let mut out = everything(&d);
            out["saved"] = json!(r.id);
            if !photo_url.is_empty() && r.photo.is_empty() {
                out["photoError"] = json!(true);
            }
            Resp::ok(out)
        }
        ("DELETE", "recette", Some(_), None) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            let mut d = lock(data);
            let Some(pos) = d.recipes.iter().position(|r| r.id == id) else { return Err(Resp::err(404, "Recette introuvable.")) };
            let r = d.recipes.remove(pos);
            remove_photo(&d, &r.photo);
            d.save_recipes();
            Resp::ok(json!({}))
        }
        ("POST", "recette", Some(_), Some(action)) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            let v = if req.body.is_empty() { json!({}) } else { req.json()? };
            let mut d = lock(data);
            if find(&mut d, id).is_none() {
                return Err(Resp::err(404, "Recette introuvable."));
            }
            match action {
                "favori" => {
                    let fav = v.get("fav").and_then(|x| x.as_bool()).unwrap_or(false);
                    find(&mut d, id).unwrap().fav = fav;
                    d.save_recipes();
                }
                "ouverte" => {
                    let r = find(&mut d, id).unwrap();
                    r.last_used = now_ms();
                    r.uses += 1;
                    d.save_recipes();
                }
                "faite" => {
                    let now = now_ms();
                    d.journal.push(Entry { recipe: id, date: now, stars: i(&v, "stars").clamp(0, 5), note: s(&v, "note", 500) });
                    d.save_journal();
                    let mut changed = false;
                    for x in d.dishes.iter_mut().filter(|x| x.recipe == id) {
                        x.last = now;
                        changed = true;
                    }
                    if changed {
                        d.save_dishes();
                    }
                }
                "courses" => {
                    // ingrédients déjà mis à l'échelle par le site (portions, moule)
                    let ings: Vec<Ing> = v.get("ings").and_then(|x| serde_json::from_value(x.clone()).ok()).unwrap_or_default();
                    let n = add_to_list(&mut d, ings);
                    return Ok(Resp::ok(json!({ "added": n, "list": list_json(&d) })));
                }
                _ => return Err(Resp::err(404, "Action inconnue.")),
            }
            Resp::ok(everything(&d))
        }
        ("POST", "journal", Some("effacer"), None) => {
            let v = req.json()?;
            let (r, dt) = (i(&v, "recipe"), i(&v, "date"));
            let mut d = lock(data);
            d.journal.retain(|e| !(e.recipe == r && e.date == dt));
            d.save_journal();
            Resp::ok(json!({ "journal": d.journal }))
        }
        ("PUT", "photo", Some(_), None) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            if req.body.len() as u64 > fetch::IMAGE_MAX {
                return Err(Resp::err(413, "Photo trop grosse (8 Mo au plus)."));
            }
            let ext = fetch::image_ext(req.body).ok_or_else(|| Resp::err(400, "Ce fichier n'est pas une photo (JPEG, PNG, WebP ou GIF)."))?;
            let mut d = lock(data);
            let Some(old) = d.recipes.iter().find(|r| r.id == id).map(|r| r.photo.clone()) else {
                return Err(Resp::err(404, "Recette introuvable."));
            };
            let file = format!("r{id}-{}.{ext}", now_ms() % 100000);
            std::fs::write(d.photo_path(&file), req.body).map_err(|_| Resp::err(500, "Enregistrement impossible."))?;
            find(&mut d, id).unwrap().photo = format!("photos/{file}");
            remove_photo(&d, &old);
            d.save_recipes();
            Resp::ok(json!({ "photo": format!("photos/{file}") }))
        }
        ("DELETE", "photo", Some(_), None) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            let mut d = lock(data);
            let Some(r) = find(&mut d, id) else { return Err(Resp::err(404, "Recette introuvable.")) };
            let old = std::mem::take(&mut r.photo);
            remove_photo(&d, &old);
            d.save_recipes();
            Resp::ok(json!({}))
        }

        // ---------- Synchronisation avec l'appli ----------
        ("POST", "synchro", None, _) => {
            let v = req.json()?;
            let mut d = lock(data);
            match crate::sync::synchro(&mut d, &v) {
                Ok(r) => Resp::ok(r),
                Err(e) => Resp::err(400, &e),
            }
        }
        ("PUT", "photo-fichier", Some(name), None) => {
            if !backup::photo_file(name).is_some_and(|f| f == name) {
                return Err(Resp::err(400, "Nom de photo incorrect."));
            }
            if req.body.len() as u64 > fetch::IMAGE_MAX || fetch::image_ext(req.body).is_none() {
                return Err(Resp::err(400, "Ce fichier n'est pas une photo (JPEG, PNG, WebP ou GIF, 8 Mo au plus)."));
            }
            let d = lock(data);
            if !crate::sync::photo_wanted(&d, name) {
                return Err(Resp::err(404, "Aucune recette n'utilise cette photo."));
            }
            std::fs::write(d.photo_path(name), req.body).map_err(|_| Resp::err(500, "Enregistrement impossible."))?;
            Resp::ok(json!({}))
        }

        // ---------- Import ----------
        ("POST", "import", Some("lien"), None) => {
            let v = req.json()?;
            let raw = s(&v, "url", 4000);
            let url = parser::find_url(&raw).unwrap_or(raw);
            fetch::check_url(&url).map_err(|e| Resp::err(400, &e))?;
            let page = fetch::get(&url, fetch::PAGE_MAX, "text/html,application/xhtml+xml").map_err(|e| Resp::err(502, &e))?;
            let html = String::from_utf8_lossy(&page.body);
            let mut r = parser::parse_page(&html).ok_or_else(|| {
                Resp::err(422, "Pas de recette lisible sur cette page. Copiez le texte de la recette et utilisez « Coller la recette ».")
            })?;
            r.source = page.url;
            Resp::ok(json!({ "draft": r }))
        }
        ("POST", "import", Some("texte"), None) => {
            let v = req.json()?;
            let t = s(&v, "texte", 200_000);
            let drafts = parser::parse_all(&t);
            if drafts.is_empty() {
                return Err(Resp::err(422, "Je ne trouve pas de recette : il faut un nom sur la première ligne et une partie « Ingrédients »."));
            }
            Resp::ok(json!({ "drafts": drafts }))
        }
        ("POST", "import", Some("plusieurs"), None) => {
            let v = req.json()?;
            let list = v.get("drafts").and_then(|x| x.as_array()).cloned().unwrap_or_default();
            let mut d = lock(data);
            let (mut added, mut replaced) = (0, 0);
            for dv in list.iter().take(500) {
                let Ok(dr) = serde_json::from_value::<Draft>(draft_defaults(dv)) else { continue };
                let mut r = Recipe {
                    id: next_id(),
                    name: dr.name,
                    servings: dr.servings,
                    unit: dr.unit,
                    source: dr.source,
                    video: dr.video,
                    notes: dr.notes,
                    prep: dr.prep,
                    cook: dr.cook,
                    rest: dr.rest,
                    group: dr.group,
                    tags: dr.tags,
                    ings: dr.ings.iter().filter_map(|l| qty::parse(l)).collect(),
                    steps: dr.steps,
                    ..Default::default()
                };
                sanitize_recipe(&mut r);
                if r.name.is_empty() {
                    continue;
                }
                // même nom = mise à jour (garde photo, favori, historique), comme l'appli
                if let Some(old) = d.recipes.iter_mut().find(|o| o.name.trim().to_lowercase() == r.name.trim().to_lowercase()) {
                    r.id = old.id;
                    r.photo = old.photo.clone();
                    r.fav = old.fav;
                    r.last_used = old.last_used;
                    r.uses = old.uses;
                    *old = r;
                    replaced += 1;
                } else {
                    d.recipes.insert(0, r);
                    added += 1;
                }
            }
            d.save_recipes();
            Resp::ok(json!({ "added": added, "replaced": replaced }))
        }

        // ---------- Sauvegarde ----------
        ("GET", "sauvegarde", None, _) => {
            let d = lock(data);
            let zip = backup::export(&d).map_err(|_| Resp::err(500, "Sauvegarde impossible."))?;
            let name = format!("aux-fourneaux-{}.zip", date_stamp());
            Resp {
                status: 200,
                ctype: "application/zip",
                body: zip,
                extra: vec![("Content-Disposition".into(), format!("attachment; filename=\"{name}\""))],
            }
        }
        ("POST", "sauvegarde", None, _) => {
            let mut d = lock(data);
            let r = backup::restore(&mut d, req.body).map_err(|e| Resp::err(400, &e))?;
            Resp::ok(json!({ "added": r.added, "kept": r.kept }))
        }

        // ---------- Courses ----------
        ("POST", "courses", Some("ajout"), None) => {
            let v = req.json()?;
            let ings: Vec<Ing> = if let Some(a) = v.get("lines").and_then(|x| x.as_array()) {
                a.iter().filter_map(|x| x.as_str()).filter_map(qty::parse).collect()
            } else {
                v.get("ings").and_then(|x| serde_json::from_value(x.clone()).ok()).unwrap_or_default()
            };
            let mut d = lock(data);
            let n = add_to_list(&mut d, ings);
            Resp::ok(json!({ "added": n, "list": list_json(&d) }))
        }
        ("POST", "courses", Some("vider"), None) => {
            let v = req.json()?;
            let all = v.get("tout").and_then(|x| x.as_bool()).unwrap_or(false);
            let mut d = lock(data);
            if all {
                d.list.clear();
            } else {
                d.list.retain(|it| !it.done);
            }
            d.save_list();
            Resp::ok(json!({ "list": list_json(&d) }))
        }
        ("POST", "courses", Some(_), Some("cocher")) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            let mut d = lock(data);
            for it in d.list.iter_mut().filter(|it| it.id == id) {
                it.done = !it.done;
            }
            d.save_list();
            Resp::ok(json!({ "list": list_json(&d) }))
        }
        ("PUT", "courses", Some(_), None) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            let v = req.json()?;
            let g = qty::parse(&s(&v, "line", 300)).ok_or_else(|| Resp::err(400, "Article vide."))?;
            let mut d = lock(data);
            for it in d.list.iter_mut().filter(|it| it.id == id) {
                it.q = g.q;
                it.u = g.u.clone();
                it.n = g.n.clone();
            }
            d.save_list();
            Resp::ok(json!({ "list": list_json(&d) }))
        }
        ("DELETE", "courses", Some(_), None) => {
            let id = id_at(p, 3).ok_or_else(|| Resp::err(400, "Identifiant incorrect."))?;
            let mut d = lock(data);
            d.list.retain(|it| it.id != id);
            d.save_list();
            Resp::ok(json!({ "list": list_json(&d) }))
        }

        // ---------- Plats habituels, tirage, menu ----------
        ("PUT", "plats", None, _) => {
            let v = req.json()?;
            let mut l: Vec<Dish> = serde_json::from_value(v).map_err(|_| Resp::err(400, "Liste de plats illisible."))?;
            l.truncate(500);
            let mut d = lock(data);
            let mut seen: Vec<String> = Vec::new();
            l.retain_mut(|x| {
                x.name = cut(&x.name, 120);
                let k = x.name.to_lowercase();
                let keep = !x.name.is_empty() && !seen.contains(&k);
                seen.push(k);
                keep
            });
            d.dishes = l;
            d.save_dishes();
            Resp::ok(json!({ "dishes": d.dishes }))
        }
        ("POST", "plats", Some("tirage"), None) => {
            let v = if req.body.is_empty() { json!({}) } else { req.json()? };
            let exclude: Vec<String> = v.get("exclude").and_then(|x| serde_json::from_value(x.clone()).ok()).unwrap_or_default();
            let d = lock(data);
            match ideas::pick(&d.dishes, now_ms(), &exclude, &mut Rng::new()) {
                Some(k) => Resp::ok(json!({ "dish": d.dishes[k] })),
                None => Resp::ok(json!({ "dish": null })),
            }
        }
        ("POST", "plats", Some("choisi"), None) => {
            let v = req.json()?;
            let name = s(&v, "name", 120).to_lowercase();
            let mut d = lock(data);
            let now = now_ms();
            for x in d.dishes.iter_mut().filter(|x| x.name.to_lowercase() == name) {
                x.last = now;
            }
            d.save_dishes();
            Resp::ok(json!({ "dishes": d.dishes }))
        }
        ("PUT", "cuissons", None, _) => {
            let v = req.json()?;
            let mut l: Vec<Cooking> = serde_json::from_value(v).map_err(|_| Resp::err(400, "Liste de cuissons illisible."))?;
            l.truncate(200);
            for k in l.iter_mut() {
                k.name = cut(&k.name, 80);
                k.note = cut(&k.note, 200);
                k.min = k.min.clamp(1, 600);
                k.stirs = Some(k.stirs.unwrap_or(0).clamp(0, 20));
            }
            l.retain(|k| !k.name.is_empty());
            let mut d = lock(data);
            d.cookings = l;
            d.save_cookings();
            Resp::ok(json!({ "cookings": d.cookings }))
        }
        ("PUT", "semaine", None, _) => {
            let v = req.json()?;
            let w = Week {
                start: i(&v, "start"),
                dishes: v
                    .get("dishes")
                    .and_then(|x| x.as_array())
                    .map(|a| a.iter().take(7).map(|x| cut(x.as_str().unwrap_or(""), 120)).collect())
                    .unwrap_or_default(),
            };
            let mut d = lock(data);
            d.week = w;
            d.save_week();
            Resp::ok(json!({ "week": d.week }))
        }
        ("POST", "semaine", Some("composer"), None) => {
            let v = if req.body.is_empty() { json!({}) } else { req.json()? };
            let mut d = lock(data);
            let idx = ideas::week(&d.dishes, now_ms(), 7, &mut Rng::new());
            let start = if i(&v, "start") > 0 { i(&v, "start") } else { now_ms() };
            d.week = Week { start, dishes: idx.iter().map(|&k| d.dishes[k].name.clone()).collect() };
            d.save_week();
            Resp::ok(json!({ "week": d.week }))
        }
        ("POST", "semaine", Some("courses"), None) => {
            let mut d = lock(data);
            let mut ings = Vec::new();
            let mut linked = 0;
            for name in d.week.dishes.clone() {
                let rid = d.dishes.iter().find(|x| x.name.to_lowercase() == name.to_lowercase()).map_or(0, |x| x.recipe);
                if let Some(r) = d.recipes.iter().find(|r| r.id == rid && rid != 0) {
                    ings.extend(r.ings.iter().cloned());
                    linked += 1;
                }
            }
            let n = add_to_list(&mut d, ings);
            Resp::ok(json!({ "added": n, "linked": linked, "list": list_json(&d) }))
        }
        ("GET", "avec", None, _) => {
            let q = cut(&req.param("q").unwrap_or_default(), 500);
            let d = lock(data);
            Resp::ok(json!({ "matches": ideas::with_what_i_have(&d.recipes, &q) }))
        }
        ("PUT", "reglages", None, _) => {
            let v = req.json()?;
            let mut d = lock(data);
            let mut st = d.settings.clone();
            merge_settings(&mut st, &v);
            d.settings = st;
            d.save_settings();
            Resp::ok(json!({ "settings": d.settings }))
        }
        _ => Resp::err(404, "Adresse inconnue."),
    })
}

fn draft_defaults(v: &Value) -> Value {
    let mut base = serde_json::to_value(Draft::default()).unwrap_or(json!({}));
    if let (Value::Object(b), Value::Object(src)) = (&mut base, v) {
        for (k, val) in src {
            if b.contains_key(k) {
                b.insert(k.clone(), val.clone());
            }
        }
    }
    base
}

fn date_stamp() -> String {
    // AAAA-MM-JJ en temps universel, sans bibliothèque de dates
    let days = now_ms() / 86_400_000;
    let (y, m, d) = civil(days);
    format!("{y:04}-{m:02}-{d:02}")
}

/// Jours depuis 1970 → (année, mois, jour) (algorithme de H. Hinnant).
fn civil(z: i64) -> (i64, u32, u32) {
    let z = z + 719_468;
    let era = z.div_euclid(146_097);
    let doe = z.rem_euclid(146_097);
    let yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365;
    let doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
    let mp = (5 * doy + 2) / 153;
    let d = (doy - (153 * mp + 2) / 5 + 1) as u32;
    let m = if mp < 10 { mp + 3 } else { mp - 9 } as u32;
    (yoe + era * 400 + if m <= 2 { 1 } else { 0 }, m, d)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn dates() {
        assert_eq!(civil(0), (1970, 1, 1));
        assert_eq!(civil(20_432), (2025, 12, 10));
        assert_eq!(url_decode("%C3%A9uf+frais"), "éuf frais");
    }

    #[test]
    fn duree_des_etapes() {
        assert_eq!(step_minutes("3. Cuire 25 min à 200 °C"), 25);
        assert_eq!(step_minutes("12) Laisser lever 1 h 30"), 90);
        assert_eq!(step_minutes("Mélanger"), 0);
    }

    #[test]
    fn nettoyage() {
        let mut r = Recipe {
            name: "  Tarte\u{0}  ".into(),
            servings: 500,
            source: "javascript:alert(1)".into(),
            photo: "../../etc/passwd".into(),
            tags: vec!["#Rapide".into(), "rapide".into(), "".into()],
            ..Default::default()
        };
        r.ings.push(Ing { q: f64::NAN, u: "g".into(), n: "farine".into() });
        sanitize_recipe(&mut r);
        assert_eq!(r.name, "Tarte");
        assert_eq!(r.servings, 99);
        assert!(r.source.is_empty());
        assert_eq!(r.photo, "photos/passwd");
        assert_eq!(r.tags, vec!["rapide"]);
        assert_eq!(r.ings[0].q, 0.0);
    }
}
