//! Idées de repas : tirage au sort « malin », menu de la semaine, « avec ce que j'ai », rayons du magasin.
//! Traduction de `Ideas.java` et `Kitchen.aisle` de l'application.

use crate::qty::norm;
use crate::store::{Dish, Recipe};
use serde::Serialize;

pub const DAY: i64 = 24 * 3600 * 1000;
/// Un plat choisi il y a moins de RECENT_DAYS jours n'est pas re-proposé (sauf s'il n'y a pas d'autre choix).
pub const RECENT_DAYS: i64 = 5;

/// Petit générateur pseudo-aléatoire (xorshift), graine tirée du système.
pub struct Rng(u64);

impl Rng {
    pub fn new() -> Rng {
        let mut b = [0u8; 8];
        let _ = getrandom::getrandom(&mut b);
        Rng(u64::from_le_bytes(b) | 1)
    }
    #[cfg(test)]
    pub fn seeded(s: u64) -> Rng {
        Rng(s | 1)
    }
    pub fn below(&mut self, n: usize) -> usize {
        let mut x = self.0;
        x ^= x << 13;
        x ^= x >> 7;
        x ^= x << 17;
        self.0 = x;
        (x % n as u64) as usize
    }
}

fn contains(l: &[String], s: &str) -> bool {
    l.iter().any(|x| x.to_lowercase() == s.to_lowercase())
}

fn candidates(dishes: &[Dish], now: i64, exclude: &[String], avoid_recent: bool) -> Vec<usize> {
    (0..dishes.len())
        .filter(|&i| {
            let d = &dishes[i];
            !contains(exclude, &d.name) && !(avoid_recent && d.last > 0 && now - d.last < RECENT_DAYS * DAY)
        })
        .collect()
}

/// Tire un plat en évitant ceux choisis récemment et ceux de « exclude » ; relâche ces règles si tout est exclu.
pub fn pick(dishes: &[Dish], now: i64, exclude: &[String], rng: &mut Rng) -> Option<usize> {
    if dishes.is_empty() {
        return None;
    }
    let mut c = candidates(dishes, now, exclude, true);
    if c.is_empty() {
        c = candidates(dishes, now, exclude, false);
    }
    if c.is_empty() {
        c = candidates(dishes, now, &[], false);
    }
    Some(c[rng.below(c.len())])
}

/// Menu de n jours : plats tous différents tant que la liste le permet.
pub fn week(dishes: &[Dish], now: i64, n: usize, rng: &mut Rng) -> Vec<usize> {
    let mut out = Vec::new();
    let mut used: Vec<String> = Vec::new();
    for _ in 0..n {
        if dishes.is_empty() {
            break;
        }
        if used.len() >= dishes.len() {
            let last = used.last().cloned().unwrap_or_default();
            used.clear();
            if dishes.len() > 1 {
                used.push(last);
            }
        }
        if let Some(k) = pick(dishes, now, &used, rng) {
            out.push(k);
            used.push(dishes[k].name.clone());
        }
    }
    out
}

// ---------- Avec ce que j'ai ----------

const STAPLES: &[&str] = &["sel", "poivre", "eau", "huile"];

fn clean(s: &str) -> String {
    let n = norm(s);
    let mut out = String::new();
    let mut space = false;
    for c in n.chars() {
        if c.is_ascii_alphanumeric() {
            if space && !out.is_empty() {
                out.push(' ');
            }
            out.push(c);
            space = false;
        } else {
            space = true;
        }
    }
    out
}

fn singular(w: &str) -> String {
    w.split_whitespace()
        .map(|x| if x.len() > 3 && (x.ends_with('s') || x.ends_with('x')) { &x[..x.len() - 1] } else { x })
        .collect::<Vec<_>>()
        .join(" ")
}

/// « oeufs, lait farine » → mots-clés normalisés (au moins 3 lettres).
pub fn terms(input: &str) -> Vec<String> {
    norm(input)
        .split(|c| c == ',' || c == ';' || c == '\n')
        .map(clean)
        .filter(|p| p.len() >= 3)
        .map(|p| singular(&p))
        .collect()
}

pub fn staple(name: &str) -> bool {
    let n = norm(name);
    let n = n.trim();
    STAPLES.iter().any(|s| n == *s || n.starts_with(&format!("{s} "))) || n.starts_with("sel ") || n.starts_with("poivre")
}

/// « oeuf » trouve « jaunes d'oeuf », « riz » ne trouve pas « chorizo ».
pub fn have(name: &str, terms: &[String]) -> bool {
    let n = format!(" {} ", singular(&clean(name)));
    terms.iter().any(|t| n.contains(&format!(" {t}")))
}

#[derive(Serialize)]
pub struct Match {
    pub id: i64,
    pub name: String,
    pub missing: Vec<String>,
    pub have: usize,
}

/// D'abord les recettes où rien ne manque, puis celles où il manque 1 ou 2 ingrédients.
pub fn with_what_i_have(recipes: &[Recipe], input: &str) -> Vec<Match> {
    let t = terms(input);
    let mut out = Vec::new();
    if t.is_empty() {
        return out;
    }
    for r in recipes {
        if r.ings.is_empty() {
            continue;
        }
        let mut m = Match { id: r.id, name: r.name.clone(), missing: vec![], have: 0 };
        for g in &r.ings {
            if have(&g.n, &t) {
                m.have += 1;
            } else if !staple(&g.n) {
                m.missing.push(g.n.clone());
            }
        }
        if m.have > 0 && m.missing.len() <= 2 {
            out.push(m);
        }
    }
    out.sort_by(|a, b| {
        a.missing
            .len()
            .cmp(&b.missing.len())
            .then(b.have.cmp(&a.have))
            .then(norm(&a.name).cmp(&norm(&b.name)))
    });
    out
}

// ---------- Rayons du magasin ----------

pub const AISLES: &[&str] = &[
    "Fruits et légumes", "Boucherie, poisson, charcuterie", "Crèmerie et œufs", "Boulangerie", "Épicerie", "Surgelés",
    "Boissons", "Autres",
];

const AISLE_WORDS: &[(usize, &[&str])] = &[
    (4, &["sucre glace", "farine", "vinaigre", "pomme de terre en flocons", "lait de coco", "tomates pelees", "tomates concassees", "tomate concassee", "coulis", "passata",
        "concentre de tomate", "puree de tomate", "pulpe de tomate", "sauce tomate", "beurre de cacahuete", "levure", "chapelure",
        "pain de mie", "jus de citron", "creme de coco", "fecule"]),
    (5, &["surgel*", "glace", "creme glacee", "frites surgelees", "petits pois surgeles"]),
    (0, &["pomme de terre", "patate", "oignon", "ail", "echalote", "carotte", "tomate", "salade", "laitue", "roquette", "mache",
        "courgette", "poivron", "champignon", "citron", "pomme", "poire", "banane", "fraise", "framboise", "myrtille", "orange",
        "persil", "ciboulette", "basilic", "thym", "romarin", "coriandre", "menthe", "aneth", "estragon", "laurier", "poireau",
        "chou", "celeri", "epinard", "concombre", "avocat", "aubergine", "brocoli", "haricot vert", "chicon", "endive", "gingembre",
        "potiron", "potimarron", "courge", "radis", "navet", "panais", "betterave", "asperge", "fenouil", "mangue", "ananas",
        "raisin frais", "kiwi", "rhubarbe", "petits pois frais", "piment frais"]),
    (1, &["viande", "boeuf", "porc", "veau", "agneau", "poulet", "dinde", "canard", "hache", "steak", "saucisse", "lard", "jambon",
        "bacon", "lardon", "chorizo", "salami", "pancetta", "filet", "escalope", "cuisse", "blanc de poulet", "cote", "roti", "saumon",
        "poisson", "cabillaud", "colin", "crevette", "moule", "scampi", "thon frais", "merguez", "boulette"]),
    (2, &["lait battu", "babeurre", "lait", "beurre", "creme", "oeuf", "fromage", "yaourt", "yogourt", "mozzarella", "parmesan",
        "emmental", "gruyere", "comte", "cheddar", "mascarpone", "ricotta", "feta", "reblochon", "raclette", "fromage blanc",
        "skyr", "pate brisee", "pate feuilletee", "pate a pizza"]),
    (3, &["pain", "baguette", "brioche", "pita", "tortilla", "wrap", "pistolet", "bun", "croissant"]),
    (6, &["eau gazeuse", "eau petillante", "biere", "vin", "jus", "soda", "cidre", "limonade"]),
    (4, &["farine", "sucre", "cassonade", "sel", "poivre", "huile", "vinaigre", "pates", "spaghetti", "macaroni", "penne", "tagliatelle",
        "lasagne", "riz", "semoule", "couscous", "chocolat", "cacao", "vanille", "cannelle", "paprika", "cumin", "curry", "muscade",
        "epice*", "moutarde", "ketchup", "mayonnaise", "sauce", "bouillon", "conserve", "miel", "confiture", "cafe", "the",
        "lentille", "pois chiche", "haricot", "maizena", "noix", "amande", "noisette", "raisin sec", "flocons", "biscuit",
        "speculoo*", "gelatine", "bicarbonate", "thon", "olive", "cornichon", "capre", "sirop", "nouilles", "quinoa"]),
];

fn words(s: &str) -> String {
    singular(&clean(s))
}

/// Rayon d'un article (« 200 g lardons fumés » → Boucherie, poisson, charcuterie).
pub fn aisle(name: &str) -> &'static str {
    let n = format!(" {} ", words(name));
    for (idx, group) in AISLE_WORDS {
        for k in group.iter() {
            let hit = if let Some(stem) = k.strip_suffix('*') {
                n.contains(&format!(" {stem}"))
            } else {
                n.contains(&format!(" {} ", words(k)))
            };
            if hit {
                return AISLES[*idx];
            }
        }
    }
    AISLES[AISLES.len() - 1]
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::qty::parse;

    fn dish(n: &str, last: i64) -> Dish {
        Dish { name: n.into(), recipe: 0, last }
    }

    #[test]
    fn tirage_evite_le_recent() {
        let now = 100 * DAY;
        let d = vec![dish("Lasagnes", now - DAY), dish("Chili", 0)];
        let mut r = Rng::seeded(7);
        for _ in 0..50 {
            assert_eq!(pick(&d, now, &[], &mut r), Some(1));
        }
        // tout est exclu : on relâche
        assert!(pick(&d, now, &["Chili".into()], &mut r).is_some());
        assert_eq!(pick(&[], now, &[], &mut r), None);
    }

    #[test]
    fn semaine_sans_doublon() {
        let d: Vec<Dish> = (0..7).map(|i| dish(&format!("P{i}"), 0)).collect();
        let w = week(&d, 0, 7, &mut Rng::seeded(3));
        let mut s = w.clone();
        s.sort();
        s.dedup();
        assert_eq!(s.len(), 7);
        let d2 = vec![dish("A", 0), dish("B", 0)];
        let w2 = week(&d2, 0, 7, &mut Rng::seeded(5));
        assert_eq!(w2.len(), 7);
        for i in 1..7 {
            assert_ne!(w2[i], w2[i - 1], "pas deux jours de suite");
        }
    }

    #[test]
    fn avec_ce_que_j_ai() {
        let mut r = Recipe::default();
        r.id = 1;
        r.name = "Omelette".into();
        r.ings = vec![parse("3 oeufs frais").unwrap(), parse("sel").unwrap(), parse("50 g jambon").unwrap()];
        let mut c = Recipe::default();
        c.id = 2;
        c.name = "Chorizo grillé".into();
        c.ings = vec![parse("1 chorizo").unwrap()];
        let m = with_what_i_have(&[r.clone(), c], "Œufs, jambon, riz");
        assert_eq!(m.len(), 1);
        assert_eq!(m[0].name, "Omelette");
        assert!(m[0].missing.is_empty());
        assert!(have("jaunes d'oeuf", &terms("oeuf")));
        assert!(!have("chorizo", &terms("riz")));
    }

    #[test]
    fn rayons() {
        assert_eq!(aisle("200 g lardons fumés"), "Boucherie, poisson, charcuterie");
        assert_eq!(aisle("haricots verts"), "Fruits et légumes");
        assert_eq!(aisle("ailes de poulet"), "Boucherie, poisson, charcuterie");
        assert_eq!(aisle("Lait de coco"), "Épicerie");
        assert_eq!(aisle("Lait battu"), "Crèmerie et œufs");
        assert_eq!(aisle("épices cajun"), "Épicerie");
        assert_eq!(aisle("truc inconnu"), "Autres");
    }
}
