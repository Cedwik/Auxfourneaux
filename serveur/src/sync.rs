//! Synchronisation avec l'application : fusion à trois (dernier état commun, téléphone, serveur).
//!
//! Le téléphone envoie ses fichiers tels quels (`local`) et l'état reçu à la synchronisation précédente (`base`).
//! Pour chaque élément : changé seulement d'un côté → ce côté gagne ; changé des deux côtés → le téléphone gagne,
//! sauf une suppression face à une modification : on garde l'élément modifié (rien n'est perdu sans le vouloir).

use crate::api::{now_ms, sanitize_recipe};
use crate::backup::photo_file;
use crate::store::{fill_stirs, Cooking, Data, Dish, Entry, Item, Recipe, Week};
use serde::de::DeserializeOwned;
use serde::Serialize;
use serde_json::{json, Value};
use std::collections::{HashMap, HashSet};

const MAX_ITEMS: usize = 5000;

fn list<T: DeserializeOwned>(v: Option<&Value>) -> Vec<T> {
    match v {
        Some(Value::Array(a)) => a.iter().take(MAX_ITEMS).filter_map(|x| serde_json::from_value(x.clone()).ok()).collect(),
        _ => vec![],
    }
}

fn canon<T: Serialize>(t: &T) -> Value {
    serde_json::to_value(t).unwrap_or(Value::Null)
}

/// Fusion à trois d'une liste d'éléments repérés par une clé. L'ordre suit le serveur, puis les nouveautés du téléphone.
pub fn merge3<T: Serialize + Clone>(base: &[T], local: &[T], server: &[T], key: impl Fn(&T) -> String) -> Vec<T> {
    let index = |l: &[T]| -> HashMap<String, (Value, T)> {
        let mut m = HashMap::new();
        for x in l {
            m.entry(key(x)).or_insert_with(|| (canon(x), x.clone()));
        }
        m
    };
    let (b, a, s) = (index(base), index(local), index(server));
    let mut order: Vec<String> = Vec::new();
    let mut seen = HashSet::new();
    for x in server.iter().chain(local.iter()) {
        let k = key(x);
        if seen.insert(k.clone()) {
            order.push(k);
        }
    }
    let mut out = Vec::new();
    for k in order {
        let bv = b.get(&k).map(|x| &x.0);
        let av = a.get(&k);
        let sv = s.get(&k);
        let a_same = av.map(|x| &x.0) == bv;
        let s_same = sv.map(|x| &x.0) == bv;
        let pick = if a_same {
            sv
        } else if s_same {
            av
        } else {
            // changé des deux côtés
            match (av, sv) {
                (None, Some(_)) => sv, // supprimé sur le téléphone, modifié sur le site : on garde
                (Some(_), None) => av, // modifié sur le téléphone, supprimé sur le site : on garde
                _ => av,
            }
        };
        if let Some((_, t)) = pick {
            out.push(t.clone());
        }
    }
    out
}

fn merge_week(base: Option<Week>, local: Option<Week>, server: Week) -> Week {
    let wrap = |w: Option<Week>| w.map(|x| vec![x]).unwrap_or_default();
    merge3(&wrap(base), &wrap(local), &[server], |_| "semaine".into()).into_iter().next().unwrap_or_default()
}

fn clean_recipes(mut l: Vec<Recipe>) -> Vec<Recipe> {
    for r in l.iter_mut() {
        sanitize_recipe(r);
    }
    l.retain(|r| r.id != 0 && !r.name.is_empty());
    l
}

fn clean_items(mut l: Vec<Item>) -> Vec<Item> {
    for it in l.iter_mut() {
        it.n = it.n.trim().chars().take(300).collect();
        it.u = it.u.trim().chars().take(30).collect();
        if !it.q.is_finite() || it.q < 0.0 || it.q > 1e7 {
            it.q = 0.0;
        }
    }
    l.retain(|it| it.id != 0 && !it.n.is_empty());
    l
}

fn clean_dishes(mut l: Vec<Dish>) -> Vec<Dish> {
    for d in l.iter_mut() {
        d.name = d.name.trim().chars().take(120).collect();
    }
    l.retain(|d| !d.name.is_empty());
    l
}

fn clean_cookings(mut l: Vec<Cooking>) -> Vec<Cooking> {
    fill_stirs(&mut l);
    for k in l.iter_mut() {
        k.name = k.name.trim().chars().take(80).collect();
        k.note = k.note.trim().chars().take(200).collect();
        k.min = k.min.clamp(1, 600);
        k.stirs = Some(k.stirs.unwrap_or(0).clamp(0, 20));
    }
    l.retain(|k| !k.name.is_empty());
    l
}

fn clean_journal(mut l: Vec<Entry>) -> Vec<Entry> {
    for e in l.iter_mut() {
        e.stars = e.stars.clamp(0, 5);
        e.note = e.note.trim().chars().take(500).collect();
    }
    l
}

fn clean_week(v: Option<&Value>) -> Option<Week> {
    let mut w: Week = serde_json::from_value(v?.clone()).ok()?;
    w.dishes = w.dishes.into_iter().take(7).map(|d| d.trim().chars().take(120).collect()).collect();
    Some(w)
}

/// Fusionne, enregistre, et renvoie l'état commun + les photos que le serveur n'a pas encore.
pub fn synchro(d: &mut Data, body: &Value) -> Value {
    let empty = json!({});
    let base = body.get("base").unwrap_or(&empty);
    let local = body.get("local").unwrap_or(&empty);

    let old_photos: HashSet<String> = d.recipes.iter().filter_map(|r| photo_file(&r.photo)).collect();

    // Une appli d'avant la 0.13 ne connaît pas le lien vidéo : on ne prend pas son absence pour un effacement.
    let mut local = local.clone();
    if let Some(Value::Array(list)) = local.get_mut("recipes") {
        let known: HashMap<i64, String> = base
            .get("recipes")
            .and_then(|b| b.as_array())
            .map(|a| a.iter().filter_map(|r| Some((r.get("id")?.as_i64()?, r.get("video")?.as_str()?.to_string()))).collect())
            .unwrap_or_default();
        for r in list.iter_mut() {
            if let Value::Object(o) = r {
                if !o.contains_key("video") {
                    let id = o.get("id").and_then(|x| x.as_i64()).unwrap_or(0);
                    let v = known.get(&id).cloned().or_else(|| d.recipes.iter().find(|x| x.id == id).map(|x| x.video.clone())).unwrap_or_default();
                    o.insert("video".into(), Value::String(v));
                }
            }
        }
    }
    let local = &local;

    d.recipes = merge3(
        &clean_recipes(list(base.get("recipes"))),
        &clean_recipes(list(local.get("recipes"))),
        &d.recipes,
        |r| r.id.to_string(),
    );
    d.list = merge3(&clean_items(list(base.get("list"))), &clean_items(list(local.get("list"))), &d.list, |x| x.id.to_string());
    d.dishes = merge3(&clean_dishes(list(base.get("dishes"))), &clean_dishes(list(local.get("dishes"))), &d.dishes, |x| x.name.to_lowercase());
    d.cookings = merge3(
        &clean_cookings(list(base.get("cookings"))),
        &clean_cookings(list(local.get("cookings"))),
        &d.cookings,
        |x| x.name.to_lowercase(),
    );
    d.journal = merge3(
        &clean_journal(list(base.get("journal"))),
        &clean_journal(list(local.get("journal"))),
        &d.journal,
        |x| format!("{}|{}", x.recipe, x.date),
    );
    d.week = merge_week(clean_week(base.get("week")), clean_week(local.get("week")), d.week.clone());

    d.save_recipes();
    d.save_list();
    d.save_dishes();
    d.save_cookings();
    d.save_journal();
    d.save_week();

    // photos des recettes supprimées : effacées si plus aucune recette ne s'en sert
    let now_photos: HashSet<String> = d.recipes.iter().filter_map(|r| photo_file(&r.photo)).collect();
    for f in old_photos.difference(&now_photos) {
        let _ = std::fs::remove_file(d.photo_path(f));
    }
    let mut missing: Vec<String> = now_photos.iter().filter(|f| !d.photo_path(f).exists()).cloned().collect();
    missing.sort();

    json!({
        "recipes": d.recipes, "list": d.list, "dishes": d.dishes, "cookings": d.cookings,
        "journal": d.journal, "week": d.week, "missingPhotos": missing, "at": now_ms(), "rev": d.rev
    })
}

/// Le téléphone envoie une photo attendue par le serveur (seulement si une recette s'en sert).
pub fn photo_wanted(d: &Data, name: &str) -> bool {
    d.recipes.iter().any(|r| photo_file(&r.photo).as_deref() == Some(name))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn dish(n: &str, last: i64) -> Dish {
        Dish { name: n.into(), recipe: 0, last }
    }
    fn names(l: &[Dish]) -> Vec<String> {
        l.iter().map(|d| format!("{}:{}", d.name, d.last)).collect()
    }
    fn k(d: &Dish) -> String {
        d.name.to_lowercase()
    }

    #[test]
    fn premiere_fois_tout_est_reuni() {
        let m = merge3(&[], &[dish("A", 0), dish("B", 1)], &[dish("B", 2), dish("C", 0)], k);
        assert_eq!(names(&m), vec!["B:1", "C:0", "A:0"], "conflit sur B : le téléphone gagne");
    }

    #[test]
    fn changements_d_un_seul_cote() {
        let base = vec![dish("A", 0), dish("B", 0), dish("C", 0)];
        // téléphone : A modifié, C supprimé ; site : B modifié, D ajouté
        let local = vec![dish("A", 5), dish("B", 0)];
        let server = vec![dish("A", 0), dish("B", 7), dish("C", 0), dish("D", 0)];
        assert_eq!(names(&merge3(&base, &local, &server, k)), vec!["A:5", "B:7", "D:0"]);
    }

    #[test]
    fn suppression_contre_modification() {
        let base = vec![dish("A", 0), dish("B", 0)];
        // A supprimé sur le téléphone mais modifié sur le site ; B modifié sur le téléphone mais supprimé sur le site
        let m = merge3(&base, &[dish("B", 3)], &[dish("A", 9)], k);
        assert_eq!(names(&m), vec!["A:9", "B:3"]);
        // supprimé des deux côtés : disparu
        assert!(merge3(&base, &[], &[], k).is_empty());
    }

    #[test]
    fn rien_ne_change_si_rien_ne_bouge() {
        let s = vec![dish("A", 1), dish("B", 2)];
        assert_eq!(merge3(&s, &s, &s, k), s);
    }

    #[test]
    fn photos_du_telephone_normalisees() {
        let dir = std::env::temp_dir().join(format!("af-sync-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        let mut d = Data::load(&dir);
        let local = json!({"recipes": [{"id": 1, "name": "Crêpes", "photo": "/data/user/0/com.auxfourneaux.app/files/photos/p1.jpg",
            "ings": [{"q": 250, "u": "g", "n": "farine"}]}], "week": {"start": 5, "dishes": ["Crêpes"]}});
        let r = synchro(&mut d, &json!({"base": {}, "local": local}));
        assert_eq!(r["recipes"][0]["photo"], "photos/p1.jpg");
        assert_eq!(r["missingPhotos"], json!(["p1.jpg"]));
        assert_eq!(r["week"]["dishes"][0], "Crêpes");
        assert!(photo_wanted(&d, "p1.jpg") && !photo_wanted(&d, "autre.jpg"));
        // deuxième synchro : le téléphone renvoie l'état reçu, avec ses chemins à lui ; rien ne change
        let mut back = r.clone();
        back["recipes"][0]["photo"] = json!("/data/user/0/com.auxfourneaux.app/files/photos/p1.jpg");
        let r2 = synchro(&mut d, &json!({"base": r, "local": back}));
        assert_eq!(r2["recipes"], r["recipes"]);
        let _ = std::fs::remove_dir_all(&dir);
    }
}
