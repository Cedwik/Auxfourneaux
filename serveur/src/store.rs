//! Données, enregistrées dans les mêmes fichiers JSON et au même format que l'application
//! (recipes.json, list.json, dishes.json, cookings.json, journal.json, week.json), pour pouvoir échanger
//! les sauvegardes et, plus tard, synchroniser le téléphone.

use crate::qty::Ing;
use serde::de::DeserializeOwned;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::fs;
use std::path::{Path, PathBuf};

fn d_servings() -> i64 {
    4
}
fn d_unit() -> String {
    "personnes".into()
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Recipe {
    pub id: i64,
    #[serde(default)]
    pub name: String,
    #[serde(default = "d_servings")]
    pub servings: i64,
    #[serde(default = "d_unit")]
    pub unit: String,
    #[serde(default)]
    pub fav: bool,
    #[serde(default, rename = "lastUsed")]
    pub last_used: i64,
    #[serde(default)]
    pub uses: i64,
    /// « photos/<fichier> » sur le serveur (chemin complet du téléphone dans l'application : seul le nom compte).
    #[serde(default)]
    pub photo: String,
    #[serde(default)]
    pub source: String,
    /// lien de la recette en vidéo (YouTube, Instagram…)
    #[serde(default)]
    pub video: String,
    #[serde(default)]
    pub notes: String,
    #[serde(default)]
    pub prep: i64,
    #[serde(default)]
    pub cook: i64,
    #[serde(default)]
    pub rest: i64,
    #[serde(default)]
    pub group: String,
    #[serde(default)]
    pub tags: Vec<String>,
    #[serde(default)]
    pub ings: Vec<Ing>,
    #[serde(default)]
    pub steps: Vec<String>,
}

impl Default for Recipe {
    fn default() -> Self {
        Recipe {
            id: 0,
            name: String::new(),
            servings: 4,
            unit: d_unit(),
            fav: false,
            last_used: 0,
            uses: 0,
            photo: String::new(),
            source: String::new(),
            video: String::new(),
            notes: String::new(),
            prep: 0,
            cook: 0,
            rest: 0,
            group: String::new(),
            tags: vec![],
            ings: vec![],
            steps: vec![],
        }
    }
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Item {
    pub id: i64,
    #[serde(default)]
    pub q: f64,
    #[serde(default)]
    pub u: String,
    #[serde(default)]
    pub n: String,
    #[serde(default)]
    pub done: bool,
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Dish {
    #[serde(default)]
    pub name: String,
    #[serde(default)]
    pub recipe: i64,
    #[serde(default)]
    pub last: i64,
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Cooking {
    #[serde(default)]
    pub name: String,
    #[serde(default = "one")]
    pub min: i64,
    #[serde(default)]
    pub note: String,
    #[serde(default)]
    pub stirs: Option<i64>,
}
fn one() -> i64 {
    1
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Entry {
    #[serde(default)]
    pub recipe: i64,
    #[serde(default)]
    pub date: i64,
    #[serde(default)]
    pub stars: i64,
    #[serde(default)]
    pub note: String,
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Default)]
pub struct Week {
    #[serde(default)]
    pub start: i64,
    #[serde(default)]
    pub dishes: Vec<String>,
}

pub fn default_cookings() -> Vec<Cooking> {
    let c = |n: &str, m: i64, no: &str, s: i64| Cooking { name: n.into(), min: m, note: no.into(), stirs: Some(s) };
    vec![
        c("Spaghetti", 16, "Induction coupée", 3),
        c("Macaroni, penne", 11, "Dans l'eau bouillante salée", 3),
        c("Riz blanc", 12, "Puis 5 min à couvert, feu coupé", 0),
        c("Riz basmati", 10, "Puis 5 min à couvert, feu coupé", 0),
        c("Couscous", 5, "Feu coupé, à couvert, dans l'eau bouillante", 0),
        c("Pommes de terre à l'eau", 20, "Départ eau froide, compter dès l'ébullition", 0),
        c("Frites, 1er bain", 6, "Huile à 160 °C", 0),
        c("Frites, 2e bain", 2, "Huile à 180 °C", 0),
        c("Œuf à la coque", 3, "Dans l'eau bouillante", 0),
        c("Œufs mollets", 6, "Puis eau froide", 0),
        c("Œufs durs", 9, "Puis eau froide", 0),
        c("Haricots verts", 10, "Dans l'eau bouillante salée", 0),
        c("Brocoli", 5, "Vapeur ou eau bouillante", 0),
    ]
}

/// Remuages d'une cuisson enregistrée sans ce champ (anciennes versions) : valeur par défaut de même nom.
pub fn fill_stirs(l: &mut [Cooking]) {
    let d = default_cookings();
    for k in l.iter_mut() {
        if k.stirs.is_none() {
            k.stirs = Some(d.iter().find(|x| x.name == k.name).and_then(|x| x.stirs).unwrap_or(0));
        }
    }
}

/// Réglages du site (communs à tous les appareils) : options, mesures, magasin, couleurs, garde-manger.
pub fn default_settings() -> Value {
    json!({
        "us": false,
        "opts": {"page": true, "voice": true, "aisles": true, "journal": true, "ideas": true, "read": false},
        "shop": "",
        "pantry": "",
        "dishSort": 0,
        "recipeSort": 0,
        "theme": "auto",
        "colors": null,
        "palettes": []
    })
}

pub struct Data {
    dir: PathBuf,
    /// Numéro de révision : augmente à chaque enregistrement (le site et l'appli voient ainsi qu'il y a du nouveau).
    pub rev: u64,
    pub recipes: Vec<Recipe>,
    pub list: Vec<Item>,
    pub dishes: Vec<Dish>,
    pub cookings: Vec<Cooking>,
    pub journal: Vec<Entry>,
    pub week: Week,
    pub settings: Value,
    /// minuteurs en cours, partagés entre appareils (hors synchronisation et hors révision)
    pub timers: Vec<crate::minuteurs::Timer>,
    /// minuteurs arrêtés (id → heure) : un appareil en retard ne peut pas les faire revenir (gardés 2 h)
    pub timers_gone: std::collections::HashMap<String, i64>,
}

fn read_json<T: DeserializeOwned>(p: &Path) -> Option<T> {
    let s = fs::read_to_string(p).ok()?;
    match serde_json::from_str(&s) {
        Ok(v) => Some(v),
        Err(e) => {
            eprintln!("Fichier illisible {} : {e}", p.display());
            None
        }
    }
}

/// Écriture sûre : fichier temporaire puis renommage (jamais de fichier à moitié écrit).
pub fn write_atomic(p: &Path, bytes: &[u8]) -> std::io::Result<()> {
    let tmp = p.with_extension("tmp");
    fs::write(&tmp, bytes)?;
    fs::rename(&tmp, p)
}

impl Data {
    pub fn load(dir: &Path) -> Data {
        let _ = fs::create_dir_all(dir.join("photos"));
        let mut cookings: Vec<Cooking> = read_json(&dir.join("cookings.json")).unwrap_or_else(default_cookings);
        fill_stirs(&mut cookings);
        let mut settings = default_settings();
        if let Some(Value::Object(saved)) = read_json::<Value>(&dir.join("reglages.json")) {
            merge_settings(&mut settings, &Value::Object(saved));
        }
        Data {
            dir: dir.to_path_buf(),
            rev: std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(1),
            recipes: read_json(&dir.join("recipes.json")).unwrap_or_default(),
            list: read_json(&dir.join("list.json")).unwrap_or_default(),
            dishes: read_json(&dir.join("dishes.json")).unwrap_or_default(),
            cookings,
            journal: read_json(&dir.join("journal.json")).unwrap_or_default(),
            week: read_json(&dir.join("week.json")).unwrap_or_default(),
            settings,
            timers: read_json(&dir.join("minuteurs.json")).unwrap_or_default(),
            timers_gone: read_json(&dir.join("minuteurs-arretes.json")).unwrap_or_default(),
        }
    }

    /// Enregistre les minuteurs (sans toucher au numéro de révision : ils changent trop souvent).
    pub fn save_timers(&self) {
        self.write_file("minuteurs.json", &self.timers);
        self.write_file("minuteurs-arretes.json", &self.timers_gone);
    }

    pub fn dir(&self) -> &Path {
        &self.dir
    }

    fn write_file<T: Serialize>(&self, file: &str, v: &T) {
        match serde_json::to_vec(v) {
            Ok(b) => {
                if let Err(e) = write_atomic(&self.dir.join(file), &b) {
                    eprintln!("Écriture impossible de {file} : {e}");
                }
            }
            Err(e) => eprintln!("Conversion impossible de {file} : {e}"),
        }
    }

    pub fn save_recipes(&mut self) {
        self.rev += 1;
        self.write_file("recipes.json", &self.recipes)
    }
    pub fn save_list(&mut self) {
        self.rev += 1;
        self.write_file("list.json", &self.list)
    }
    pub fn save_dishes(&mut self) {
        self.rev += 1;
        self.write_file("dishes.json", &self.dishes)
    }
    pub fn save_cookings(&mut self) {
        self.rev += 1;
        self.write_file("cookings.json", &self.cookings)
    }
    pub fn save_journal(&mut self) {
        self.rev += 1;
        self.write_file("journal.json", &self.journal)
    }
    pub fn save_week(&mut self) {
        self.rev += 1;
        self.write_file("week.json", &self.week)
    }
    pub fn save_settings(&mut self) {
        self.rev += 1;
        self.write_file("reglages.json", &self.settings)
    }

    pub fn photo_path(&self, file: &str) -> PathBuf {
        self.dir.join("photos").join(file)
    }
}

/// Ne garde que les clés connues des réglages, avec le bon type (rien d'autre n'est enregistré).
pub fn merge_settings(into: &mut Value, from: &Value) {
    let (Value::Object(dst), Value::Object(src)) = (into, from) else { return };
    let keys: Vec<String> = dst.keys().cloned().collect();
    for k in keys {
        let Some(v) = src.get(&k) else { continue };
        let cur = &dst[&k];
        let ok = match (k.as_str(), cur, v) {
            ("colors", _, Value::Null) | ("colors", _, Value::Object(_)) => true,
            ("theme", _, Value::String(s)) => ["auto", "clair", "sombre", "perso"].contains(&s.as_str()),
            (_, Value::Bool(_), Value::Bool(_)) => true,
            (_, Value::String(_), Value::String(s)) => s.chars().count() <= 2000,
            (_, Value::Number(_), Value::Number(_)) => true,
            ("palettes", _, Value::Array(a)) => a.len() <= 30,
            ("opts", _, Value::Object(_)) => true,
            _ => false,
        };
        if !ok {
            continue;
        }
        if k == "opts" {
            let mut o = dst["opts"].clone();
            if let (Value::Object(d), Value::Object(s)) = (&mut o, v) {
                for (ok_, val) in s {
                    if d.contains_key(ok_) && val.is_boolean() {
                        d.insert(ok_.clone(), val.clone());
                    }
                }
            }
            dst.insert(k, o);
        } else if k == "colors" {
            dst.insert(k, clean_colors(v));
        } else if k == "palettes" {
            let list: Vec<Value> = v
                .as_array()
                .unwrap()
                .iter()
                .filter_map(|p| {
                    let name = p.get("name")?.as_str()?.chars().take(40).collect::<String>();
                    let c = clean_colors(p.get("colors")?);
                    if c.is_null() {
                        None
                    } else {
                        Some(json!({"name": name, "colors": c}))
                    }
                })
                .collect();
            dst.insert(k, Value::Array(list));
        } else {
            dst.insert(k, v.clone());
        }
    }
}

pub const COLOR_KEYS: &[&str] = &["bg", "card", "acc", "accLight", "txt", "sub", "line", "onAcc"];

/// Couleurs « #RRGGBB » ou « #RRGGBBAA » seulement, pour les huit rôles connus.
fn clean_colors(v: &Value) -> Value {
    let Value::Object(m) = v else { return Value::Null };
    let mut out = serde_json::Map::new();
    for k in COLOR_KEYS {
        if let Some(Value::String(s)) = m.get(*k) {
            let hex = s.strip_prefix('#').unwrap_or("");
            if (hex.len() == 6 || hex.len() == 8) && hex.chars().all(|c| c.is_ascii_hexdigit()) {
                out.insert((*k).into(), Value::String(format!("#{}", hex.to_uppercase())));
            }
        }
    }
    if out.len() == COLOR_KEYS.len() {
        Value::Object(out)
    } else {
        Value::Null
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn lit_le_format_de_l_appli() {
        let s = r#"[{"id":1733400000000123,"name":"Crêpes","servings":20,"unit":"crêpes","fav":true,"lastUsed":5,"uses":2,
            "photo":"/data/user/0/com.auxfourneaux.app/files/photos/p1.jpg","source":"","notes":"","prep":10,"cook":0,"rest":60,
            "group":"Desserts","tags":["rapide"],"ings":[{"q":250,"u":"g","n":"farine"}],"steps":["Mélanger"]}, {"id":2}]"#;
        let r: Vec<Recipe> = serde_json::from_str(s).unwrap();
        assert_eq!(r[0].unit, "crêpes");
        assert_eq!(r[0].ings[0].q, 250.0);
        assert_eq!(r[1].servings, 4);
        let back = serde_json::to_value(&r[0]).unwrap();
        assert_eq!(back["lastUsed"], 5);
        let mut k: Vec<Cooking> = serde_json::from_str(r#"[{"name":"Spaghetti","min":16,"note":""},{"name":"Riz","min":12}]"#).unwrap();
        fill_stirs(&mut k);
        assert_eq!(k[0].stirs, Some(3));
        assert_eq!(k[1].stirs, Some(0));
    }

    #[test]
    fn reglages_filtres() {
        let mut s = default_settings();
        merge_settings(
            &mut s,
            &json!({"us": true, "shop": "Colruyt", "pirate": 1, "opts": {"voice": false, "x": true, "page": "oui"},
                "theme": "rose", "colors": {"bg": "#fff"},
                "palettes": [{"name": "Nuit", "colors": {"bg":"#111111","card":"#222222","acc":"#33AA55","accLight":"#224433",
                    "txt":"#EEEEEE","sub":"#AAAAAA","line":"#333333","onAcc":"#000000"}}]}),
        );
        assert_eq!(s["us"], true);
        assert_eq!(s["shop"], "Colruyt");
        assert!(s.get("pirate").is_none());
        assert_eq!(s["opts"]["voice"], false);
        assert_eq!(s["opts"]["page"], true);
        assert!(s["opts"].get("x").is_none());
        assert_eq!(s["theme"], "auto");
        assert!(s["colors"].is_null(), "couleurs incomplètes refusées");
        assert_eq!(s["palettes"][0]["colors"]["acc"], "#33AA55");
    }
}
