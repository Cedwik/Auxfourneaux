//! Lecture d'une ligne d'ingrédient et fusion pour la liste de courses.
//! Traduction fidèle de `Qty.java` de l'application (mêmes règles, mêmes résultats).

use serde::{Deserialize, Serialize};

#[derive(Clone, Debug, PartialEq, Serialize, Deserialize, Default)]
pub struct Ing {
    #[serde(default)]
    pub q: f64, // 0 = pas de quantité (« sel », « poivre »…)
    #[serde(default)]
    pub u: String, // forme canonique, "" = à la pièce
    #[serde(default)]
    pub n: String,
}

const UNITS: &[&str] = &[
    "cuillères à soupe", "cuillère à soupe", "cuil. à soupe", "c. à soupe", "càs",
    "cuillères à café", "cuillère à café", "cuil. à café", "c. à café", "càc",
    "c. à s.", "c. à c.", "c.à.s.", "c.à.c.", "c.à.s", "c.à.c", "cas", "cac", "cs", "cc",
    "kg", "mg", "g", "cl", "dl", "ml", "l",
    "pincées", "pincée", "sachets", "sachet", "gousses", "gousse", "tranches", "tranche",
    "boîtes", "boîte", "verres", "verre", "tasses", "tasse", "brins", "brin",
    "feuilles", "feuille", "bottes", "botte",
];

const WORD_UNITS: &[&str] = &["pincée", "sachet", "gousse", "tranche", "boîte", "verre", "tasse", "brin", "feuille", "botte"];

/// Minuscules sans accents, « œ » → « oe » (comme `Search.norm`).
pub fn norm(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    for c in s.chars().flat_map(|c| c.to_lowercase()) {
        match c {
            'à' | 'â' | 'ä' | 'á' | 'ã' | 'å' => out.push('a'),
            'é' | 'è' | 'ê' | 'ë' => out.push('e'),
            'î' | 'ï' | 'í' | 'ì' => out.push('i'),
            'ô' | 'ö' | 'ó' | 'ò' | 'õ' => out.push('o'),
            'ù' | 'û' | 'ü' | 'ú' => out.push('u'),
            'ç' => out.push('c'),
            'ñ' => out.push('n'),
            'ÿ' => out.push('y'),
            'œ' => out.push_str("oe"),
            'æ' => out.push_str("ae"),
            _ => out.push(c),
        }
    }
    out
}

fn frac(c: char) -> f64 {
    match c {
        '½' => 0.5,
        '¼' => 0.25,
        '¾' => 0.75,
        '⅓' => 1.0 / 3.0,
        '⅔' => 2.0 / 3.0,
        _ => 0.0,
    }
}

fn canon(u: &str) -> String {
    if u == "cs" || u == "cas" || u == "càs" || u.starts_with("c.à.s") || u.ends_with("soupe") {
        return "c. à s.".into();
    }
    if u == "cc" || u == "cac" || u == "càc" || u.starts_with("c.à.c") || u.ends_with("café") {
        return "c. à c.".into();
    }
    for w in WORD_UNITS {
        if u == format!("{w}s") {
            return (*w).into();
        }
    }
    u.into()
}

fn num_of(chars: &[char]) -> f64 {
    chars.iter().collect::<String>().replace(',', ".").parse().unwrap_or(0.0)
}

/// « 200 g de farine », « 1 1/2 c. à s. sucre », « 3 œufs », « sel » → Ing (None si ligne vide).
pub fn parse(line: &str) -> Option<Ing> {
    let s: Vec<char> = line.trim().chars().collect();
    if s.is_empty() {
        return None;
    }
    let n = s.len();
    let mut i = 0;
    let mut v = -1.0;
    while i < n && (s[i].is_ascii_digit() || ((s[i] == '.' || s[i] == ',') && i > 0 && i + 1 < n && s[i + 1].is_ascii_digit())) {
        i += 1;
    }
    if i > 0 {
        v = num_of(&s[..i]);
        if i < n && s[i] == '/' {
            let mut k = i + 1;
            while k < n && s[k].is_ascii_digit() {
                k += 1;
            }
            if k > i + 1 {
                let d = num_of(&s[i + 1..k]);
                if d > 0.0 {
                    v /= d;
                }
                i = k;
            }
        } else {
            let mut j = i;
            while j < n && s[j] == ' ' {
                j += 1;
            }
            let mut k = j;
            while k < n && s[k].is_ascii_digit() {
                k += 1;
            }
            if k > j && k < n && s[k] == '/' {
                let mut e = k + 1;
                while e < n && s[e].is_ascii_digit() {
                    e += 1;
                }
                if e > k + 1 {
                    let d = num_of(&s[k + 1..e]);
                    if d > 0.0 {
                        v += num_of(&s[j..k]) / d;
                        i = e;
                    }
                }
            }
        }
    }
    if i < n {
        let f = frac(s[i]);
        if f > 0.0 {
            v = if v < 0.0 { 0.0 } else { v } + f;
            i += 1;
        }
    }
    let whole: String = s.iter().collect();
    if v < 0.0 {
        return Some(Ing { q: 0.0, u: String::new(), n: whole });
    }
    let mut rest: String = s[i..].iter().collect::<String>().trim().to_string();
    let low = rest.to_lowercase();
    let mut unit = String::new();
    for u in UNITS {
        if low.starts_with(u) {
            let after = low[u.len()..].chars().next();
            if after.map_or(true, |c| !c.is_alphabetic()) {
                unit = canon(u);
                // même longueur en octets : `low` et `rest` ne diffèrent que par la casse des lettres ASCII ou accentuées
                rest = rest.chars().skip(u.chars().count()).collect::<String>().trim().to_string();
                break;
            }
        }
    }
    let lr = rest.to_lowercase();
    if lr.starts_with("de ") {
        rest = rest.chars().skip(3).collect::<String>().trim().to_string();
    } else if lr.starts_with("d'") || lr.starts_with("d’") {
        rest = rest.chars().skip(2).collect::<String>().trim().to_string();
    }
    if rest.is_empty() {
        rest = unit.clone();
        unit.clear();
    }
    Some(Ing { q: v, u: unit, n: rest })
}

pub fn mass_factor(u: &str) -> f64 {
    match u {
        "mg" => 0.001,
        "g" => 1.0,
        "kg" => 1000.0,
        _ => 0.0,
    }
}

pub fn vol_factor(u: &str) -> f64 {
    match u {
        "ml" => 1.0,
        "cl" => 10.0,
        "dl" => 100.0,
        "l" => 1000.0,
        _ => 0.0,
    }
}

pub fn key(name: &str) -> String {
    let mut k = name.trim().to_lowercase().replace('œ', "oe");
    while k.ends_with('s') || k.ends_with('x') {
        k.pop();
    }
    k
}

/// Ajoute « add » dans « into » si même ingrédient et unités compatibles.
pub fn merge(into: &mut Ing, add: &Ing) -> bool {
    if key(&into.n) != key(&add.n) {
        return false;
    }
    if add.q <= 0.0 {
        return true;
    }
    if into.q <= 0.0 {
        into.q = add.q;
        into.u = add.u.clone();
        return true;
    }
    let (m1, m2) = (mass_factor(&into.u), mass_factor(&add.u));
    if m1 > 0.0 && m2 > 0.0 {
        into.q = into.q * m1 + add.q * m2;
        into.u = "g".into();
        return true;
    }
    let (v1, v2) = (vol_factor(&into.u), vol_factor(&add.u));
    if v1 > 0.0 && v2 > 0.0 {
        into.q = into.q * v1 + add.q * v2;
        into.u = "ml".into();
        return true;
    }
    if into.u == add.u {
        into.q += add.q;
        return true;
    }
    false
}

#[cfg(test)]
mod tests {
    use super::*;

    fn p(s: &str) -> Ing {
        parse(s).unwrap()
    }

    #[test]
    fn lecture() {
        assert_eq!(p("200 g de farine"), Ing { q: 200.0, u: "g".into(), n: "farine".into() });
        assert_eq!(p("1 1/2 c. à s. sucre"), Ing { q: 1.5, u: "c. à s.".into(), n: "sucre".into() });
        assert_eq!(p("3 œufs"), Ing { q: 3.0, u: "".into(), n: "œufs".into() });
        assert_eq!(p("sel"), Ing { q: 0.0, u: "".into(), n: "sel".into() });
        assert_eq!(p("½ citron").q, 0.5);
        assert_eq!(p("1½ l lait"), Ing { q: 1.5, u: "l".into(), n: "lait".into() });
        assert_eq!(p("2 gousses d'ail"), Ing { q: 2.0, u: "gousse".into(), n: "ail".into() });
        assert_eq!(p("2 gros oignons").u, "");
        assert_eq!(p("0,5 l d’eau"), Ing { q: 0.5, u: "l".into(), n: "eau".into() });
        assert_eq!(p("1/4 c. à c. de sel").q, 0.25);
        assert_eq!(p("2 Cuillères à soupe miel").u, "c. à s.");
        assert!(parse("   ").is_none());
    }

    #[test]
    fn fusion() {
        let mut a = p("200 g farine");
        assert!(merge(&mut a, &p("0,5 kg farine")));
        assert_eq!((a.q, a.u.as_str()), (700.0, "g"));
        let mut b = p("20 cl lait");
        assert!(merge(&mut b, &p("1 l laits")));
        assert_eq!((b.q, b.u.as_str()), (1200.0, "ml"));
        let mut c = p("2 œufs");
        assert!(merge(&mut c, &p("1 oeuf")));
        assert_eq!(c.q, 3.0);
        let mut d = p("1 c. à s. sucre");
        assert!(!merge(&mut d, &p("100 g sucre")));
        assert!(!merge(&mut d, &p("1 c. à s. sel")));
    }

    #[test]
    fn sans_accents() {
        assert_eq!(norm("Crème Brûlée œuf"), "creme brulee oeuf");
    }
}
