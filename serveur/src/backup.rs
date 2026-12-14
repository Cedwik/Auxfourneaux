//! Sauvegarde au format de l'application (.zip : recettes.json, dishes.json, cookings.json, journal.json, photos/…),
//! pour passer les recettes du téléphone au site et inversement (Paramètres > Sauvegarde dans l'appli).

use crate::fetch::image_ext;
use crate::store::{fill_stirs, Cooking, Data, Dish, Entry, Recipe};
use std::collections::{HashMap, HashSet};
use std::io::{Cursor, Read, Write};

const MAX_ENTRY: u64 = 20 * 1024 * 1024;
const MAX_TOTAL: u64 = 200 * 1024 * 1024;
const MAX_ENTRIES: usize = 5000;

pub fn export(d: &Data) -> Result<Vec<u8>, String> {
    let mut zip = zip::ZipWriter::new(Cursor::new(Vec::new()));
    let opt = zip::write::SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);
    let mut put = |name: &str, bytes: &[u8]| -> Result<(), String> {
        zip.start_file(name, opt).map_err(|e| e.to_string())?;
        zip.write_all(bytes).map_err(|e| e.to_string())
    };
    put("recettes.json", &serde_json::to_vec(&d.recipes).map_err(|e| e.to_string())?)?;
    put("dishes.json", &serde_json::to_vec(&d.dishes).map_err(|e| e.to_string())?)?;
    put("cookings.json", &serde_json::to_vec(&d.cookings).map_err(|e| e.to_string())?)?;
    put("journal.json", &serde_json::to_vec(&d.journal).map_err(|e| e.to_string())?)?;
    let mut done = HashSet::new();
    for r in &d.recipes {
        let Some(file) = photo_file(&r.photo) else { continue };
        if !done.insert(file.clone()) {
            continue;
        }
        if let Ok(b) = std::fs::read(d.photo_path(&file)) {
            put(&format!("photos/{file}"), &b)?;
        }
    }
    let cur = zip.finish().map_err(|e| e.to_string())?;
    Ok(cur.into_inner())
}

/// Nom de fichier sûr d'une photo (« /data/…/photos/p1.jpg » ou « photos/p1.jpg » → « p1.jpg »).
pub fn photo_file(path: &str) -> Option<String> {
    let name = path.rsplit(['/', '\\']).next()?.trim();
    // « compte-… » : ancien nom des photos de profil, jamais une photo de recette
    if name.is_empty() || name.len() > 100 || name.starts_with('.') || name.starts_with("compte-") {
        return None;
    }
    if !name.chars().all(|c| c.is_ascii_alphanumeric() || c == '.' || c == '_' || c == '-') {
        return None;
    }
    Some(name.to_string())
}

pub struct Restored {
    pub added: usize,
    pub kept: usize,
}

/// Comme l'application : les recettes absentes sont ajoutées, celles déjà présentes (même id) sont gardées ;
/// plats, cuissons (même nom) et journal (même recette et même date) : on ajoute ceux qui manquent.
pub fn restore(d: &mut Data, bytes: &[u8]) -> Result<Restored, String> {
    let mut zip = zip::ZipArchive::new(Cursor::new(bytes)).map_err(|_| "Ce fichier n'est pas une sauvegarde Aux Fourneaux (.zip).".to_string())?;
    if zip.len() > MAX_ENTRIES {
        return Err("Sauvegarde trop grande.".into());
    }
    let mut json: Option<String> = None;
    let mut extras: HashMap<String, String> = HashMap::new();
    let mut photos: HashMap<String, Vec<u8>> = HashMap::new();
    let mut total = 0u64;
    for i in 0..zip.len() {
        let f = zip.by_index(i).map_err(|_| "Sauvegarde abîmée.".to_string())?;
        let name = f.name().to_string();
        if name.contains("..") || f.is_dir() {
            continue;
        }
        let mut b = Vec::new();
        f.take(MAX_ENTRY + 1).read_to_end(&mut b).map_err(|_| "Sauvegarde abîmée.".to_string())?;
        if b.len() as u64 > MAX_ENTRY {
            return Err(format!("Fichier trop gros dans la sauvegarde : {name}"));
        }
        total += b.len() as u64;
        if total > MAX_TOTAL {
            return Err("Sauvegarde trop grande.".into());
        }
        match name.as_str() {
            "recettes.json" => json = Some(String::from_utf8_lossy(&b).into_owned()),
            "dishes.json" | "cookings.json" | "journal.json" => {
                extras.insert(name, String::from_utf8_lossy(&b).into_owned());
            }
            n if n.starts_with("photos/") => {
                if let Some(file) = photo_file(&n[7..]) {
                    photos.insert(file, b);
                }
            }
            _ => {}
        }
    }
    let json = json.ok_or("Ce fichier n'est pas une sauvegarde Aux Fourneaux (recettes.json manquant).")?;
    let incoming: Vec<Recipe> = serde_json::from_str(&json).map_err(|_| "recettes.json illisible.".to_string())?;
    let mut ids: HashSet<i64> = d.recipes.iter().map(|r| r.id).collect();
    let (mut added, mut kept) = (0, 0);
    for mut r in incoming {
        if r.id == 0 || ids.contains(&r.id) {
            kept += 1;
            continue;
        }
        crate::api::sanitize_recipe(&mut r);
        r.photo = match photo_file(&r.photo).and_then(|f| photos.get(&f).map(|b| (f, b))) {
            Some((f, b)) if image_ext(b).is_some() => {
                let path = d.photo_path(&f);
                if !path.exists() {
                    let _ = std::fs::write(&path, b);
                }
                format!("photos/{f}")
            }
            _ => String::new(),
        };
        ids.insert(r.id);
        d.recipes.push(r);
        added += 1;
    }
    d.save_recipes();
    if let Some(s) = extras.get("dishes.json") {
        if let Ok(l) = serde_json::from_str::<Vec<Dish>>(s) {
            for x in l {
                let n = x.name.trim().chars().take(120).collect::<String>();
                if !n.is_empty() && !d.dishes.iter().any(|y| y.name.to_lowercase() == n.to_lowercase()) {
                    let recipe = d.recipes.iter().find(|r| crate::qty::norm(r.name.trim()) == crate::qty::norm(&n)).map_or(0, |r| r.id);
                    d.dishes.push(Dish { name: n, recipe, last: 0 });
                }
            }
            d.save_dishes();
        }
    }
    if let Some(s) = extras.get("journal.json") {
        if let Ok(l) = serde_json::from_str::<Vec<Entry>>(s) {
            for e in l {
                if !d.journal.iter().any(|x| x.recipe == e.recipe && x.date == e.date) {
                    d.journal.push(Entry { stars: e.stars.clamp(0, 5), note: e.note.chars().take(500).collect(), ..e });
                }
            }
            d.save_journal();
        }
    }
    if let Some(s) = extras.get("cookings.json") {
        if let Ok(mut l) = serde_json::from_str::<Vec<Cooking>>(s) {
            fill_stirs(&mut l);
            for k in l {
                if !k.name.trim().is_empty() && !d.cookings.iter().any(|x| x.name.to_lowercase() == k.name.to_lowercase()) {
                    d.cookings.push(Cooking { min: k.min.clamp(1, 600), ..k });
                }
            }
            d.save_cookings();
        }
    }
    Ok(Restored { added, kept })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn noms_de_photos() {
        assert_eq!(photo_file("/data/user/0/com.auxfourneaux.app/files/photos/p_12.jpg").as_deref(), Some("p_12.jpg"));
        assert_eq!(photo_file("photos/../../etc/passwd").as_deref(), Some("passwd"));
        assert_eq!(photo_file("photos/.htaccess"), None);
        assert_eq!(photo_file("photos/a b.jpg"), None);
        assert_eq!(photo_file(""), None);
    }

    #[test]
    fn aller_retour() {
        let dir = std::env::temp_dir().join(format!("af-test-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        let mut a = Data::load(&dir.join("a"));
        let mut r = Recipe { id: 42, name: "Crêpes".into(), photo: "photos/c.jpg".into(), ..Default::default() };
        r.ings.push(crate::qty::parse("250 g farine").unwrap());
        a.recipes.push(r);
        std::fs::write(a.photo_path("c.jpg"), [0xFF, 0xD8, 0xFF, 0xE0, 1, 2, 3]).unwrap();
        a.dishes.push(Dish { name: "Crêpes".into(), recipe: 42, last: 9 });
        a.journal.push(Entry { recipe: 42, date: 5, stars: 4, note: "bon".into() });
        let zip = export(&a).unwrap();
        let mut b = Data::load(&dir.join("b"));
        let res = restore(&mut b, &zip).unwrap();
        assert_eq!((res.added, res.kept), (1, 0));
        assert_eq!(b.recipes[0].photo, "photos/c.jpg");
        assert!(b.photo_path("c.jpg").exists());
        assert_eq!(b.dishes[0].recipe, 42);
        assert_eq!(b.journal.len(), 1);
        assert_eq!(b.cookings.len(), 13, "cuissons identiques : rien d'ajouté");
        let again = restore(&mut b, &zip).unwrap();
        assert_eq!((again.added, again.kept), (0, 1));
        assert_eq!(b.journal.len(), 1);
        assert!(restore(&mut b, b"pas un zip").is_err());
        let _ = std::fs::remove_dir_all(&dir);
    }
}
