//! Lecture d'une recette : page web (bloc schema.org « Recipe ») ou texte collé.
//! Traduction de `RecipeParser.java` et `Times.java` de l'application.

use serde::{Deserialize, Serialize};
use serde_json::Value;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct Draft {
    pub name: String,
    pub servings: i64,
    pub unit: String,
    pub ings: Vec<String>,
    pub steps: Vec<String>,
    pub image: String,
    pub notes: String,
    pub source: String,
    #[serde(default)]
    pub video: String,
    pub group: String,
    pub tags: Vec<String>,
    pub prep: i64,
    pub cook: i64,
    pub rest: i64,
}

impl Default for Draft {
    fn default() -> Self {
        Draft {
            name: String::new(),
            servings: 4,
            unit: "personnes".into(),
            ings: vec![],
            steps: vec![],
            image: String::new(),
            notes: String::new(),
            source: String::new(),
            video: String::new(),
            group: String::new(),
            tags: vec![],
            prep: 0,
            cook: 0,
            rest: 0,
        }
    }
}

// ---------- Durées ----------

fn digits_at(c: &[char], mut i: usize) -> (Option<i64>, usize) {
    let s = i;
    while i < c.len() && c[i].is_ascii_digit() {
        i += 1;
    }
    if i == s || i - s > 6 {
        return (None, i);
    }
    (c[s..i].iter().collect::<String>().parse().ok(), i)
}

fn skip_sp(c: &[char], mut i: usize) -> usize {
    while i < c.len() && c[i].is_whitespace() {
        i += 1;
    }
    i
}

/// Mot d'unité à la position i : renvoie (genre, fin) ; genre 'h' ou 'm'. Le mot ne doit pas être suivi d'une lettre.
fn unit_at(c: &[char], i: usize) -> Option<(char, usize)> {
    let rest: String = c[i..].iter().take(9).collect::<String>().to_lowercase();
    for (w, k) in [("heures", 'h'), ("heure", 'h'), ("minutes", 'm'), ("minute", 'm'), ("min", 'm'), ("mn", 'm'), ("h", 'h')] {
        if rest.starts_with(w) {
            let end = i + w.chars().count();
            let next = c.get(end).copied();
            if next.map_or(true, |x| !(x.is_ascii_alphabetic() || "éèêàç".contains(x))) {
                return Some((k, end));
            }
        }
    }
    None
}

/// « 1 h 30 », « 1h30 », « 90 min », « 2 heures », « 45 » (minutes) → minutes ; 0 si rien.
pub fn parse_time(s: &str) -> i64 {
    let c: Vec<char> = s.chars().collect();
    // d'abord une durée en heures, puis en minutes (comme Times.java)
    for pass in ['h', 'm'] {
        let mut i = 0;
        while i < c.len() {
            if c[i].is_ascii_digit() && (i == 0 || !c[i - 1].is_ascii_digit()) {
                let (n, e) = digits_at(&c, i);
                if let Some(n) = n {
                    let j = skip_sp(&c, e);
                    if let Some((k, ue)) = unit_at(&c, j) {
                        if k == pass {
                            if k == 'm' {
                                return n;
                            }
                            let j2 = skip_sp(&c, ue);
                            let (m, e2) = digits_at(&c, j2);
                            if let Some(m) = m {
                                let j3 = skip_sp(&c, e2);
                                // « 1 h 30 » ou « 1 h 30 min », mais pas « 1 h 30 g »
                                let ok = match unit_at(&c, j3) {
                                    Some(('m', _)) => true,
                                    _ => c.get(j3).map_or(true, |x| !x.is_alphabetic()),
                                };
                                if ok {
                                    return n * 60 + m;
                                }
                            }
                            return n * 60;
                        }
                    }
                }
                i = e;
            } else {
                i += 1;
            }
        }
    }
    let t = s.trim();
    if !t.is_empty() && t.len() <= 3 && t.chars().all(|x| x.is_ascii_digit()) {
        return t.parse().unwrap_or(0);
    }
    0
}

/// Le texte n'est-il qu'une durée (« 30 min », « 1 h 15 ») ?
pub fn is_pure_time(s: &str) -> bool {
    let t = s.trim().trim_end_matches('.').trim();
    if t.is_empty() || parse_time(t) <= 0 {
        return false;
    }
    t.chars().all(|x| x.is_ascii_digit() || x.is_whitespace() || "hHeuresminMINtUT".contains(x))
}

/// « PT1H30M », « PT45M », « P0DT2H » → minutes.
pub fn iso_time(s: &str) -> i64 {
    let s = s.trim().to_uppercase();
    let Some(rest) = s.strip_prefix('P') else { return 0 };
    let (mut total, mut num, mut in_time) = (0i64, String::new(), false);
    for ch in rest.chars() {
        match ch {
            '0'..='9' => num.push(ch),
            'T' => in_time = true,
            'D' if !in_time => {
                total += num.parse::<i64>().unwrap_or(0) * 1440;
                num.clear()
            }
            'H' if in_time => {
                total += num.parse::<i64>().unwrap_or(0) * 60;
                num.clear()
            }
            'M' if in_time => {
                total += num.parse::<i64>().unwrap_or(0);
                num.clear()
            }
            'S' if in_time => num.clear(),
            '.' => {}
            _ => return 0,
        }
    }
    total
}

// ---------- Texte ----------

fn heading(line: &str) -> Option<&'static str> {
    let k: String = line
        .chars()
        .filter(|c| !"#*_:= \t".contains(*c))
        .collect::<String>()
        .to_lowercase()
        .replace(['é', 'è'], "e");
    if k.is_empty() || k.chars().count() > 20 {
        return None;
    }
    match k.as_str() {
        "ingredients" | "ingredient" => Some("ing"),
        "etapes" | "etape" | "preparation" | "instructions" => Some("steps"),
        "notes" | "note" | "astuces" | "astuce" | "conseils" => Some("notes"),
        _ => None,
    }
}

pub fn find_url(text: &str) -> Option<String> {
    let i = text.find("http://").or_else(|| text.find("https://"))?;
    let u: String = text[i..].chars().take_while(|c| !c.is_whitespace() && !"\"'<>".contains(*c)).collect();
    Some(u)
}

pub fn split_tags(s: &str) -> Vec<String> {
    let mut out: Vec<String> = Vec::new();
    for t in s.split([',', ';']) {
        let t = t.replace('#', "").trim().to_lowercase();
        if !t.is_empty() && !out.contains(&t) {
            out.push(t);
        }
    }
    out
}

fn strip_bullet(line: &str, numbers: bool) -> String {
    let mut t = line.trim_start_matches(|c: char| "•·*-–".contains(c)).trim().to_string();
    if numbers && t.len() == line.trim().len() {
        let digits: String = t.chars().take_while(|c| c.is_ascii_digit()).collect();
        if !digits.is_empty() {
            let after = t[digits.len()..].trim_start();
            if after.starts_with('.') || after.starts_with(')') {
                t = after[1..].trim().to_string();
            }
        }
    }
    t
}

fn leading_number(s: &str) -> Option<(i64, String)> {
    let d: String = s.chars().take_while(|c| c.is_ascii_digit()).collect();
    if d.is_empty() {
        return None;
    }
    Some((d.parse().ok()?, s[d.len()..].to_string()))
}

/// Plusieurs recettes dans un texte, séparées par une ligne « ===== ».
pub fn parse_all(text: &str) -> Vec<Draft> {
    let text = text.replace('\r', "");
    let mut parts: Vec<String> = vec![String::new()];
    for line in text.split('\n') {
        let t = line.trim();
        if t.len() >= 3 && t.chars().all(|c| c == '=') {
            parts.push(String::new());
        } else {
            let last = parts.last_mut().unwrap();
            last.push_str(line);
            last.push('\n');
        }
    }
    parts.iter().filter_map(|p| parse_text(p)).collect()
}

/// Recette en texte : première ligne = nom, « Pour 8 personnes », titres « Ingrédients », « Étapes », « Notes ».
pub fn parse_text(text: &str) -> Option<Draft> {
    let mut r = Draft { servings: -1, ..Default::default() };
    let mut section = 0;
    let mut notes = String::new();
    for raw in text.replace('\r', "").split('\n') {
        let line = raw.trim();
        if let Some(h) = heading(line) {
            section = match h {
                "ing" => 1,
                "steps" => 2,
                _ => 3,
            };
            continue;
        }
        if line.is_empty() {
            if section == 3 && !notes.is_empty() {
                notes.push('\n');
            }
            continue;
        }
        if line.to_lowercase().replace(' ', "").starts_with("source:") {
            if let Some(u) = find_url(line) {
                r.source = u;
                continue;
            }
        }
        let lv = crate::qty::norm(line).replace([' ', '*'], "");
        if lv.starts_with("video:") || lv.starts_with("lienvideo:") || lv.starts_with("recetteenvideo:") {
            if let Some(u) = find_url(line) {
                r.video = u;
                continue;
            }
        }
        if section == 0 && !r.name.is_empty() {
            let low = line.to_lowercase().replace('*', "").trim().to_string();
            if low.starts_with("groupe") && line.contains(':') {
                r.group = line[line.find(':').unwrap() + 1..].replace('*', "").trim().to_string();
                continue;
            }
            if let Some(p) = line.find(':') {
                let after = line[p + 1..].replace('*', "");
                if is_pure_time(&after) {
                    if low.starts_with("préparation") || low.starts_with("preparation") {
                        r.prep = parse_time(&after);
                        continue;
                    }
                    if low.starts_with("cuisson") {
                        r.cook = parse_time(&after);
                        continue;
                    }
                    if ["repos", "attente", "levée", "levee"].iter().any(|k| low.starts_with(k)) {
                        r.rest = parse_time(&after);
                        continue;
                    }
                }
            }
            if low.starts_with("tags") && line.contains(':') {
                r.tags = split_tags(&line[line.find(':').unwrap() + 1..]);
                continue;
            }
        }
        match section {
            0 => {
                if r.name.is_empty() {
                    r.name = line.trim_matches(|c: char| "#* 🍽️\u{fe0f}".contains(c)).trim().to_string();
                    continue;
                }
                if r.servings < 0 {
                    let low = line.replace('*', "").trim().to_lowercase();
                    // « Pour : 20 crêpes », « Personnes : 4 », « Pour 6 personnes »
                    for k in ["pour", "quantité", "quantite", "rendement", "personnes", "personne"] {
                        if let Some(rest) = low.strip_prefix(k) {
                            let rest = rest.trim_start().trim_start_matches(':').trim_start();
                            if let Some((n, u)) = leading_number(rest) {
                                r.servings = n;
                                let u = u.trim().trim_end_matches(|c: char| "*.:;!".contains(c)).trim().to_string();
                                if !u.is_empty() {
                                    r.unit = u;
                                }
                            }
                            break;
                        }
                    }
                    if r.servings < 0 {
                        // « 4 personnes », « 4 pers. »
                        let w: Vec<&str> = low.split_whitespace().collect();
                        for i in 0..w.len().saturating_sub(1) {
                            if let Ok(n) = w[i].parse::<i64>() {
                                if w[i + 1].starts_with("pers") || w[i + 1].starts_with("part") {
                                    r.servings = n;
                                }
                            }
                        }
                    }
                }
            }
            1 => {
                let t = strip_bullet(line, false);
                if !t.is_empty() {
                    r.ings.push(t);
                }
            }
            2 => {
                let t = strip_bullet(line, true);
                if !t.is_empty() {
                    r.steps.push(t);
                }
            }
            _ => {
                notes.push_str(line);
                notes.push('\n');
            }
        }
    }
    r.notes = notes.trim().to_string();
    if r.servings < 1 || r.servings > 99 {
        r.servings = 4;
    }
    if r.name.is_empty() || r.ings.is_empty() {
        return None;
    }
    Some(r)
}

// ---------- Page web ----------

fn find_ci(hay: &str, needle: &str, from: usize) -> Option<usize> {
    let h = hay.as_bytes();
    let n = needle.as_bytes();
    if n.is_empty() || from >= h.len() || n.len() > h.len() - from {
        return None;
    }
    (from..=h.len().saturating_sub(n.len())).find(|&i| h[i..i + n.len()].eq_ignore_ascii_case(n))
}

/// Blocs <script type="application/ld+json">…</script> de la page.
fn ld_blocks(html: &str) -> Vec<String> {
    let mut out = Vec::new();
    let mut pos = 0;
    while let Some(s) = find_ci(html, "<script", pos) {
        let Some(gt) = html[s..].find('>').map(|g| s + g) else { break };
        let tag = &html[s..gt];
        let Some(end) = find_ci(html, "</script>", gt) else { break };
        if find_ci(tag, "application/ld+json", 0).is_some() {
            let mut b = html[gt + 1..end].trim();
            b = b.trim_start_matches("<!--").trim_end_matches("-->").trim();
            out.push(b.to_string());
        }
        pos = end + 9;
    }
    out
}

fn is_recipe(t: Option<&Value>) -> bool {
    match t {
        Some(Value::String(s)) => s == "Recipe",
        Some(Value::Array(a)) => a.iter().any(|v| v.as_str() == Some("Recipe")),
        _ => false,
    }
}

fn find_recipe(v: &Value, depth: u32) -> Option<&Value> {
    if depth > 6 {
        return None;
    }
    match v {
        Value::Object(m) => {
            if is_recipe(m.get("@type")) {
                return Some(v);
            }
            m.values().find_map(|x| find_recipe(x, depth + 1))
        }
        Value::Array(a) => a.iter().find_map(|x| find_recipe(x, depth + 1)),
        _ => None,
    }
}

fn str_of(v: Option<&Value>) -> String {
    match v {
        Some(Value::String(s)) => s.clone(),
        Some(Value::Number(n)) => n.to_string(),
        _ => String::new(),
    }
}

fn add_steps(v: Option<&Value>, out: &mut Vec<String>, depth: u32) {
    if depth > 4 {
        return;
    }
    match v {
        Some(Value::String(s)) => {
            let s = s.replace("<br>", "\n").replace("<br/>", "\n").replace("<br />", "\n").replace("</p>", "\n").replace("</li>", "\n");
            for line in s.split('\n') {
                let t = clean(line);
                if !t.is_empty() {
                    out.push(t);
                }
            }
        }
        Some(Value::Array(a)) => a.iter().for_each(|x| add_steps(Some(x), out, depth + 1)),
        Some(Value::Object(m)) => {
            if m.get("itemListElement").is_some() {
                add_steps(m.get("itemListElement"), out, depth + 1)
            } else if m.get("text").is_some() {
                add_steps(m.get("text"), out, depth + 1)
            } else if m.get("name").is_some() {
                add_steps(m.get("name"), out, depth + 1)
            }
        }
        _ => {}
    }
}

fn capitalize(s: &str) -> String {
    let mut c = s.chars();
    match c.next() {
        Some(f) => f.to_uppercase().collect::<String>() + c.as_str(),
        None => String::new(),
    }
}

fn build(m: &Value) -> Draft {
    let mut r = Draft { name: clean(&str_of(m.get("name"))), ..Default::default() };
    let mut y = m.get("recipeYield");
    if let Some(Value::Array(a)) = y {
        y = a.first();
    }
    match y {
        Some(Value::Number(n)) => r.servings = n.as_f64().unwrap_or(4.0).round() as i64,
        Some(Value::String(s)) => {
            let s = s.trim();
            if let Some(start) = s.find(|c: char| c.is_ascii_digit()) {
                if let Some((n, rest)) = leading_number(&s[start..]) {
                    r.servings = n;
                    let u: String = rest.chars().take_while(|c| !c.is_ascii_digit() && *c != ',' && *c != '(').collect();
                    let u = clean(&u);
                    if u.chars().count() > 1 && u.chars().count() < 30 {
                        r.unit = u.to_lowercase();
                    }
                }
            }
        }
        _ => {}
    }
    if r.servings < 1 || r.servings > 99 {
        r.servings = 4;
    }
    let ing = m.get("recipeIngredient").or_else(|| m.get("ingredients"));
    if let Some(Value::Array(a)) = ing {
        for o in a {
            let t = clean(&str_of(Some(o)));
            if !t.is_empty() {
                r.ings.push(t);
            }
        }
    }
    add_steps(m.get("recipeInstructions"), &mut r.steps, 0);
    let mut cat = m.get("recipeCategory");
    if let Some(Value::Array(a)) = cat {
        cat = a.first();
    }
    if let Some(Value::String(s)) = cat {
        r.group = capitalize(&clean(s));
    }
    let kw = match m.get("keywords") {
        Some(Value::Array(a)) => a.iter().map(|x| str_of(Some(x))).collect::<Vec<_>>().join(","),
        other => str_of(other),
    };
    if !kw.is_empty() {
        r.tags = split_tags(&clean(&kw));
        r.tags.truncate(6);
    }
    r.prep = iso_time(&str_of(m.get("prepTime")));
    r.cook = iso_time(&str_of(m.get("cookTime")));
    let total = iso_time(&str_of(m.get("totalTime")));
    if total > r.prep + r.cook {
        r.rest = total - r.prep - r.cook;
    }
    let mut img = m.get("image");
    if let Some(Value::Array(a)) = img {
        img = a.first();
    }
    if let Some(Value::Object(o)) = img {
        img = o.get("url");
    }
    if let Some(Value::String(s)) = img {
        r.image = s.trim().to_string();
    }
    // vidéo de la recette (schema.org VideoObject)
    let mut vid = m.get("video");
    if let Some(Value::Array(a)) = vid {
        vid = a.first();
    }
    if let Some(Value::Object(o)) = vid {
        for k in ["url", "embedUrl", "contentUrl"] {
            let u = str_of(o.get(k)).trim().to_string();
            if crate::fetch::check_url(&u).is_ok() {
                r.video = u;
                break;
            }
        }
    }
    r
}

/// None si la page ne contient pas de recette lisible.
pub fn parse_page(html: &str) -> Option<Draft> {
    for b in ld_blocks(html) {
        let Ok(root) = serde_json::from_str::<Value>(&b) else { continue };
        if let Some(rec) = find_recipe(&root, 0) {
            let r = build(rec);
            if !r.name.is_empty() && !r.ings.is_empty() {
                return Some(r);
            }
        }
    }
    from_page_text(html)
}

// ---------- Pages sans bloc schema.org (Julie Andrieu…) : lecture des titres de la page ----------
// Même règles que `RecipeParser.fromPageText` de l'application.

/// Ligne de la page : (niveau de titre 1 à 6, ou 0 pour du texte ; texte).
fn page_lines(html: &str) -> Vec<(u8, String)> {
    let low = html.to_ascii_lowercase();
    let b = html.as_bytes();
    let mut out: Vec<(u8, String)> = Vec::new();
    let mut cur = String::new();
    let mut level = 0u8;
    let mut i = 0;
    let flush = |cur: &mut String, level: &mut u8, out: &mut Vec<(u8, String)>| {
        let t = decode_entities(cur).replace('\u{a0}', " ").split_whitespace().collect::<Vec<_>>().join(" ");
        if !t.is_empty() {
            out.push((*level, t));
        }
        cur.clear();
        *level = 0;
    };
    while i < b.len() {
        if b[i] == b'<' {
            let Some(end) = html[i..].find('>').map(|e| i + e) else { break };
            let tag = &low[i + 1..end];
            let name: String = tag.trim_start_matches('/').chars().take_while(|c| c.is_ascii_alphanumeric()).collect();
            let closing = tag.starts_with('/');
            if tag.starts_with("!--") {
                i = low[i..].find("-->").map_or(b.len(), |e| i + e + 3);
                continue;
            }
            // blocs ignorés en entier
            if !closing && ["script", "style", "noscript", "svg", "header", "footer", "nav", "form", "button", "select", "iframe"].contains(&name.as_str()) {
                let close = format!("</{name}");
                i = low[end..].find(&close).map_or(b.len(), |e| end + e);
                i = low[i..].find('>').map_or(b.len(), |e| i + e + 1);
                continue;
            }
            let heading = name.len() == 2 && name.starts_with('h') && (b'1'..=b'6').contains(&name.as_bytes()[1]);
            if heading || ["p", "li", "div", "br", "tr", "dt", "dd", "ul", "ol", "section", "article", "main", "table"].contains(&name.as_str()) {
                flush(&mut cur, &mut level, &mut out);
                if heading && !closing {
                    level = name.as_bytes()[1] - b'0';
                }
            } else {
                cur.push(' ');
            }
            i = end + 1;
        } else {
            let next = html[i..].find('<').map_or(html.len(), |e| i + e);
            cur.push_str(&html[i..next]);
            i = next;
        }
    }
    flush(&mut cur, &mut level, &mut out);
    out
}

fn letters(t: &str) -> String {
    crate::qty::norm(t).chars().map(|c| if c.is_ascii_lowercase() { c } else { ' ' }).collect::<String>().split_whitespace().collect::<Vec<_>>().join(" ")
}

fn ing_heading(t: &str) -> bool {
    letters(t).starts_with("ingredient")
}

fn step_heading(t: &str) -> bool {
    let k = letters(t);
    ["preparation", "etape", "la recette", "recette pas", "pas a pas", "instructions", "realisation", "deroule", "methode", "progression", "la preparation", "les etapes"]
        .iter()
        .any(|w| k.starts_with(w))
}

fn stop_line(t: &str) -> bool {
    let k = crate::qty::norm(t);
    ["partager", "commentaire", "vous aimerez", "a decouvrir", "recettes similaires", "newsletter", "imprimer la recette", "voir aussi", "dans la meme categorie", "notez cette recette"]
        .iter()
        .any(|w| k.starts_with(w))
}

fn meta_content(html: &str, prop: &str) -> Option<String> {
    let low = html.to_ascii_lowercase();
    let mut pos = 0;
    while let Some(s) = low[pos..].find("<meta").map(|x| pos + x) {
        let end = low[s..].find('>').map_or(low.len(), |e| s + e);
        let tag = &html[s..end];
        let tl = &low[s..end];
        if tl.contains(&format!("\"{prop}\"")) || tl.contains(&format!("'{prop}'")) {
            if let Some(c) = tl.find("content=") {
                // guillemet ASCII obligatoire ; sinon (« content=> », caractère accentué…) on passe
                let q = tag.as_bytes().get(c + 8).copied().unwrap_or(b' ');
                if q != b'"' && q != b'\'' {
                    pos = end;
                    continue;
                }
                let Some(rest) = tag.get(c + 9..) else {
                    pos = end;
                    continue;
                };
                if let Some(e) = rest.find(q as char) {
                    return Some(decode_entities(&rest[..e]).trim().to_string());
                }
            }
        }
        pos = end;
    }
    None
}

/// Recette lue d'après les titres « Ingrédients » et « Préparation / La recette pas à pas… ».
pub fn from_page_text(html: &str) -> Option<Draft> {
    let lines = page_lines(html);
    let mut ing = None;
    let mut step = None;
    for (i, (lvl, t)) in lines.iter().enumerate() {
        let n = t.chars().count();
        if ing.is_none() && n <= 40 && ing_heading(t) {
            ing = Some(i);
        } else if ing.is_some() && n <= 60 && step_heading(t) && (*lvl > 0 || n <= 30) {
            step = Some(i);
            break;
        }
    }
    let (ing, step) = (ing?, step?);
    let mut r = Draft { servings: 4, ..Default::default() };
    r.name = lines.iter().find(|(l, _)| *l == 1).map(|(_, t)| t.clone()).or_else(|| meta_content(html, "og:title")).unwrap_or_default();
    if r.name.is_empty() {
        return None;
    }
    for (lvl, t) in &lines[ing + 1..step] {
        let t = t.trim_start_matches(|c: char| "•·*-–".contains(c)).trim();
        let n = t.chars().count();
        if *lvl > 0 || t.ends_with(':') || !(2..=160).contains(&n) {
            continue; // « Pour la garniture : »
        }
        r.ings.push(t.to_string());
    }
    let step_level = if lines[step].0 > 0 { lines[step].0 } else { 9 };
    for (lvl, t) in &lines[step + 1..] {
        if r.steps.len() >= 60 || stop_line(t) {
            break;
        }
        if *lvl > 0 {
            let k = crate::qty::norm(t);
            if (k.starts_with("etape") || k.starts_with("step")) && k.chars().any(|c| c.is_ascii_digit()) {
                continue; // « Étape 2 »
            }
            if *lvl <= step_level || !r.steps.is_empty() {
                break;
            }
            continue;
        }
        let digits = t.chars().take_while(|c| c.is_ascii_digit()).count();
        let mut t = t.as_str();
        if (1..=2).contains(&digits) {
            let after = t[digits..].trim_start();
            if after.starts_with('.') || after.starts_with(')') {
                t = after[1..].trim();
            }
        }
        if t.chars().count() < 4 || t.chars().all(|c| c.is_ascii_digit()) {
            continue;
        }
        r.steps.push(t.to_string());
    }
    // temps et quantité, cherchés avant les ingrédients
    let mut serves_found = false;
    for (_, t) in &lines[..ing] {
        let k = crate::qty::norm(t);
        let rest = match t.find(':') {
            Some(p) => t[p + 1..].trim().to_string(),
            None => t.split_once(' ').map(|x| x.1.to_string()).unwrap_or_default(),
        };
        if k.starts_with("preparation") && is_pure_time(&rest) {
            r.prep = parse_time(&rest);
        } else if k.starts_with("cuisson") && is_pure_time(&rest) {
            r.cook = parse_time(&rest);
        } else if (k.starts_with("repos") || k.starts_with("levee") || k.starts_with("attente")) && parse_time(&rest) > 0 && rest.len() < 30 {
            r.rest = parse_time(&rest);
        }
        if !serves_found {
            if let Some((n, unit)) = serves(t) {
                r.servings = n;
                r.unit = unit;
                serves_found = true;
            }
        }
    }
    r.image = meta_content(html, "og:image").unwrap_or_default();
    if r.ings.is_empty() || r.steps.is_empty() {
        return None;
    }
    Some(r)
}

/// « Pour 1 à 2 pizzas » → (2, « pizzas ») ; « Pour : 6 personnes » → (6, « personnes »).
fn serves(t: &str) -> Option<(i64, String)> {
    let low = t.to_lowercase();
    let p = low.find("pour")?;
    let w: Vec<&str> = low[p + 4..].trim_start_matches([' ', ':']).split_whitespace().collect();
    let mut n: i64 = w.first()?.parse().ok()?;
    let mut k = 1;
    if w.len() > 3 && ["à", "a", "-"].contains(&w[1]) {
        if let Ok(m) = w[2].parse::<i64>() {
            n = m;
            k = 3;
        }
    }
    let unit: String = w.get(k)?.chars().filter(|c| c.is_alphabetic()).collect();
    if !(1..=99).contains(&n) || !(3..=20).contains(&unit.chars().count()) {
        return None;
    }
    Some((n, unit))
}

fn decode_entities(s: &str) -> String {
    if !s.contains('&') {
        return s.to_string();
    }
    let named = [
        ("amp", "&"), ("quot", "\""), ("apos", "'"), ("lt", "<"), ("gt", ">"), ("nbsp", " "),
        ("eacute", "é"), ("egrave", "è"), ("ecirc", "ê"), ("euml", "ë"), ("agrave", "à"), ("acirc", "â"),
        ("icirc", "î"), ("iuml", "ï"), ("ocirc", "ô"), ("ugrave", "ù"), ("ucirc", "û"), ("ccedil", "ç"), ("oelig", "œ"),
        ("Eacute", "É"), ("deg", "°"), ("frac12", "½"), ("frac14", "¼"), ("frac34", "¾"), ("rsquo", "’"), ("lsquo", "‘"),
        ("hellip", "…"), ("laquo", "«"), ("raquo", "»"), ("ndash", "–"), ("mdash", "—"),
    ];
    let mut out = String::new();
    let mut rest = s;
    while let Some(i) = rest.find('&') {
        out.push_str(&rest[..i]);
        let after = &rest[i + 1..];
        let end = after.find(';').filter(|&e| e > 0 && e <= 10);
        let mut done = false;
        if let Some(e) = end {
            let ent = &after[..e];
            let rep = if let Some(h) = ent.strip_prefix("#x").or_else(|| ent.strip_prefix("#X")) {
                u32::from_str_radix(h, 16).ok().and_then(char::from_u32).map(|c| c.to_string())
            } else if let Some(d) = ent.strip_prefix('#') {
                d.parse::<u32>().ok().and_then(char::from_u32).map(|c| c.to_string())
            } else {
                named.iter().find(|(k, _)| *k == ent).map(|(_, v)| v.to_string())
            };
            if let Some(r) = rep {
                out.push_str(&r);
                rest = &after[e + 1..];
                done = true;
            }
        }
        if !done {
            out.push('&');
            rest = after;
        }
    }
    out.push_str(rest);
    out
}

/// Retire les balises HTML, décode les entités courantes et resserre les espaces.
pub fn clean(s: &str) -> String {
    let mut no_tags = String::with_capacity(s.len());
    let mut in_tag = false;
    for c in s.chars() {
        match c {
            '<' => {
                in_tag = true;
                no_tags.push(' ')
            }
            '>' if in_tag => in_tag = false,
            _ if !in_tag => no_tags.push(c),
            _ => {}
        }
    }
    decode_entities(&no_tags).replace('\u{a0}', " ").split_whitespace().collect::<Vec<_>>().join(" ")
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn durees() {
        assert_eq!(parse_time("1 h 30"), 90);
        assert_eq!(parse_time("1h30"), 90);
        assert_eq!(parse_time("90 min"), 90);
        assert_eq!(parse_time("2 heures"), 120);
        assert_eq!(parse_time("45"), 45);
        assert_eq!(parse_time("Cuire 25 minutes à 200 °C"), 25);
        assert_eq!(parse_time("150 g de farine"), 0);
        assert_eq!(parse_time("4 haricots"), 0);
        assert!(is_pure_time(" 30 min"));
        assert!(!is_pure_time("25 min à 200 °C"));
        assert_eq!(iso_time("PT1H30M"), 90);
        assert_eq!(iso_time("P0DT2H"), 120);
        assert_eq!(iso_time("PT45M"), 45);
        assert_eq!(iso_time("n'importe quoi"), 0);
    }

    #[test]
    fn texte() {
        let v = parse_text("Gratin\nVidéo : https://youtu.be/x\nIngrédients\n1 kg pommes de terre\n").unwrap();
        assert_eq!(v.video, "https://youtu.be/x");
        let t = "🍽️ *Crêpes*\nPour : 20 crêpes\nPréparation : 10 min\nRepos : 1 h\nTags : rapide, #sucré\n\nIngrédients\n- 250 g farine\n• 4 œufs\n\nÉtapes :\n1. Mélanger.\n2) Cuire.\n\nAstuces\nUn peu de rhum.";
        let r = parse_text(t).unwrap();
        assert_eq!(r.name, "Crêpes");
        assert_eq!((r.servings, r.unit.as_str()), (20, "crêpes"));
        assert_eq!((r.prep, r.rest), (10, 60));
        assert_eq!(r.tags, vec!["rapide", "sucré"]);
        assert_eq!(r.ings, vec!["250 g farine", "4 œufs"]);
        assert_eq!(r.steps, vec!["Mélanger.", "Cuire."]);
        assert_eq!(r.notes, "Un peu de rhum.");
        let two = parse_all("A\nIngrédients\n1 oeuf\n=====\nB\n4 personnes\nIngrédients\nsel\n");
        assert_eq!(two.len(), 2);
        assert_eq!(two[1].servings, 4);
        assert!(parse_text("Juste un titre").is_none());
    }

    #[test]
    fn page() {
        let html = r#"<html><head><script type="application/ld+json">
        {"@context":"https://schema.org","@graph":[{"@type":"WebPage"},{"@type":["Recipe"],"name":"Tarte &amp; pommes",
        "recipeYield":"6 parts","recipeIngredient":["200 g de farine","3 pommes"],
        "recipeInstructions":[{"@type":"HowToSection","itemListElement":[{"@type":"HowToStep","text":"Étaler <b>la pâte</b>."}]},"Cuire 30 min."],
        "recipeCategory":["dessert"],"keywords":"tarte, pomme, facile","prepTime":"PT20M","cookTime":"PT30M","totalTime":"PT1H10M",
        "image":{"url":"https://exemple.org/t.jpg"}}]}</script></head></html>"#;
        let r = parse_page(html).unwrap();
        assert_eq!(r.name, "Tarte & pommes");
        assert_eq!((r.servings, r.unit.as_str()), (6, "parts"));
        assert_eq!(r.steps, vec!["Étaler la pâte .", "Cuire 30 min."]);
        assert_eq!(r.group, "Dessert");
        assert_eq!((r.prep, r.cook, r.rest), (20, 30, 20));
        assert_eq!(r.image, "https://exemple.org/t.jpg");
        assert!(parse_page("<html>rien</html>").is_none());
    }

    #[test]
    fn page_sans_schema() {
        let r = parse_page(include_str!("../../tests/pages/julie.html")).unwrap();
        assert_eq!(r.name, "La pizza traditionnelle d'Alba Pezzone");
        assert_eq!((r.servings, r.unit.as_str()), (2, "pizzas"));
        assert_eq!((r.prep, r.cook, r.rest), (30, 10, 600));
        assert_eq!(r.ings.len(), 8, "sans « Pour la garniture : »");
        assert_eq!(r.ings[0], "320 g d’eau de Naples (l'eau du robinet de Paris fonctionne très bien)");
        assert_eq!(r.steps.len(), 4, "sans « Vous aimerez aussi »");
        assert!(r.image.ends_with("pezzone.jpg"));
        assert!(parse_page("<html><h1>Rien</h1><p>texte</p></html>").is_none());
    }

    #[test]
    fn meta_mal_formee_sans_panne() {
        assert_eq!(meta_content("<meta property=\"og:title\" content=>", "og:title"), None);
        assert_eq!(meta_content("<meta property=\"og:title\" content=é>", "og:title"), None);
        assert_eq!(meta_content("<meta property='og:title' content='Tarte'>", "og:title").as_deref(), Some("Tarte"));
        assert_eq!(crate::api::url_decode("%aé%41"), "%aéA");
    }
}
