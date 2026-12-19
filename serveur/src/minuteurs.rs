//! Minuteurs en cours, partagés entre le casque, le téléphone et le site (une liste par cuisine).
//! Pas de rapport avec la synchronisation des recettes : la liste est petite, lue souvent, et chaque
//! appareil fait sonner lui-même ses minuteurs à l'heure dite.
//! Les durées voyagent en relatif (« dans » : millisecondes restantes) : aucun appareil n'a besoin
//! d'avoir la même heure que le serveur.

use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

pub const MAX: usize = 30;
const NOM_MAX: usize = 80;
const DUREE_MAX_S: i64 = 24 * 3600;
/// Un minuteur terminé, ou en pause et oublié, disparaît tout seul au bout de ce délai.
const OUBLI_SONNE_MS: i64 = 2 * 3600 * 1000;
const OUBLI_PAUSE_MS: i64 = 24 * 3600 * 1000;

#[derive(Serialize, Deserialize, Clone, Debug, Default, PartialEq)]
#[serde(default)]
pub struct Timer {
    pub id: String,
    pub nom: String,
    /// durée réglée (secondes)
    pub duree: i64,
    /// « tourne », « pause » ou « sonne »
    pub etat: String,
    /// fin (heure du serveur, ms) quand il tourne
    pub fin: i64,
    /// temps restant (secondes) en pause
    pub reste: i64,
    /// dernier changement (heure du serveur, ms), toujours croissant
    pub maj: i64,
    /// « casque », « telephone » ou « site »
    pub source: String,
}

pub fn id_valide(id: &str) -> bool {
    (4..=32).contains(&id.len()) && id.bytes().all(|b| b.is_ascii_digit() || b.is_ascii_lowercase())
}

/// Ce que voient les appareils : « dans » au lieu de l'heure de fin.
pub fn vue(t: &Timer, now: i64) -> Value {
    json!({
        "id": t.id, "nom": t.nom, "duree": t.duree, "etat": t.etat,
        "dans": if t.etat == "tourne" { (t.fin - now).max(0) } else { 0 },
        "reste": t.reste, "maj": t.maj, "source": t.source
    })
}

/// Retire ce qui est fini depuis longtemps. Renvoie vrai si la liste a changé.
pub fn oublier(list: &mut Vec<Timer>, now: i64) -> bool {
    let avant = list.len();
    list.retain(|t| match t.etat.as_str() {
        "tourne" => now - t.fin < OUBLI_SONNE_MS,
        "sonne" => now - t.maj < OUBLI_SONNE_MS,
        _ => now - t.maj < OUBLI_PAUSE_MS,
    });
    list.len() != avant
}

/// Les arrêts plus vieux que ce délai sont oubliés.
pub const OUBLI_ARRET_MS: i64 = 2 * 3600 * 1000;

/// Minuteur reçu d'un appareil, vérifié. `maj` est posée ici par le serveur.
pub fn recu(id: &str, v: &Value, now: i64, ancien_maj: i64) -> Result<Timer, String> {
    if !id_valide(id) {
        return Err("Identifiant de minuteur incorrect.".into());
    }
    let nom: String = v.get("nom").and_then(|x| x.as_str()).unwrap_or("").chars().filter(|c| !c.is_control()).take(NOM_MAX).collect();
    let nom = nom.trim().to_string();
    // un champ présent doit être un entier (« dix » n'est pas pris pour zéro)
    for k in ["duree", "dans", "reste"] {
        if v.get(k).is_some_and(|x| !x.is_null() && x.as_i64().is_none()) {
            return Err("Nombre incorrect.".into());
        }
    }
    let entier = |k: &str| v.get(k).and_then(|x| x.as_i64());
    let duree = entier("duree").unwrap_or(0);
    if !(0..=DUREE_MAX_S).contains(&duree) {
        return Err("Durée incorrecte.".into());
    }
    let etat = v.get("etat").and_then(|x| x.as_str()).unwrap_or("");
    let mut t = Timer {
        id: id.to_string(),
        nom: if nom.is_empty() { "Minuteur".into() } else { nom },
        duree,
        etat: etat.to_string(),
        fin: 0,
        reste: 0,
        maj: now.max(ancien_maj + 1),
        source: match v.get("source").and_then(|x| x.as_str()) {
            Some(s @ ("casque" | "telephone" | "site")) => s.to_string(),
            _ => "site".into(),
        },
    };
    match etat {
        "tourne" => {
            let dans = entier("dans").ok_or("Temps restant manquant.")?;
            if !(0..=DUREE_MAX_S * 1000).contains(&dans) {
                return Err("Temps restant incorrect.".into());
            }
            t.fin = now + dans;
        }
        "pause" => {
            let reste = entier("reste").unwrap_or(0);
            if !(0..=DUREE_MAX_S).contains(&reste) {
                return Err("Temps restant incorrect.".into());
            }
            t.reste = reste;
        }
        "sonne" => {}
        _ => return Err("État de minuteur inconnu.".into()),
    }
    Ok(t)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn verifications() {
        let now = 1_000_000;
        let t = recu("abcd1234", &json!({"nom": "Pâtes\u{7}", "duree": 600, "etat": "tourne", "dans": 590_000, "source": "casque"}), now, 0).unwrap();
        assert_eq!((t.nom.as_str(), t.fin, t.maj, t.source.as_str()), ("Pâtes", now + 590_000, now, "casque"));
        assert_eq!(vue(&t, now + 90_000)["dans"], 500_000);
        assert_eq!(vue(&t, now + 900_000)["dans"], 0);
        // maj toujours croissante, même si l'horloge recule
        assert_eq!(recu("abcd1234", &json!({"etat": "sonne"}), now - 50, now).unwrap().maj, now + 1);
        for (id, v) in [
            ("ab", json!({"etat": "pause"})),
            ("ABCD1234", json!({"etat": "pause"})),
            ("abcd/../x", json!({"etat": "pause"})),
            ("abcd1234", json!({"etat": "autre"})),
            ("abcd1234", json!({"etat": "tourne"})),
            ("abcd1234", json!({"etat": "tourne", "dans": -5})),
            ("abcd1234", json!({"etat": "tourne", "dans": 1e15})),
            ("abcd1234", json!({"etat": "pause", "reste": 999_999})),
            ("abcd1234", json!({"etat": "pause", "duree": -1})),
            ("abcd1234", json!({"etat": "pause", "duree": "dix"})),
            ("abcd1234", json!({"etat": "pause", "reste": 1.5})),
        ] {
            assert!(recu(id, &v, now, 0).is_err(), "{id} {v}");
        }
        let long = "x".repeat(100);
        assert_eq!(recu("abcd1234", &json!({"etat": "pause", "nom": long}), now, 0).unwrap().nom.chars().count(), 80);
    }

    #[test]
    fn oubli() {
        let now = 10 * 3600 * 1000;
        let mk = |etat: &str, fin: i64, maj: i64| Timer { id: "abcd".into(), etat: etat.into(), fin, maj, ..Default::default() };
        let mut l = vec![mk("tourne", now - 1000, 0), mk("tourne", now - 3 * 3600 * 1000, 0), mk("sonne", 0, now - 60_000), mk("sonne", 0, now - 3 * 3600 * 1000), mk("pause", 0, now - 3600 * 1000)];
        assert!(oublier(&mut l, now));
        assert_eq!(l.len(), 3);
    }
}
