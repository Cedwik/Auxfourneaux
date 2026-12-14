//! Comptes du site, comme NidPie : nom et mot de passe (argon2id), rôle, photo, invitations à usage unique.
//! Tout le monde partage la même cuisine (recettes, courses…) ; le rôle dit qui peut modifier.

use argon2::password_hash::{PasswordHash, PasswordHasher, PasswordVerifier, SaltString};
use argon2::Argon2;
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::path::{Path, PathBuf};

pub const OWNER: &str = "proprietaire";
pub const MEMBER: &str = "membre";
pub const READER: &str = "lecture";
const INVITE_DAYS: i64 = 7;

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Account {
    pub id: String,
    pub name: String,
    pub hash: String,
    pub role: String,
    #[serde(default)]
    pub photo: bool,
    #[serde(default)]
    pub created: i64,
}

#[derive(Clone, Debug, Serialize, Deserialize, PartialEq)]
pub struct Invite {
    /// empreinte SHA-256 du jeton (le jeton lui-même n'est jamais enregistré)
    pub hash: String,
    pub role: String,
    pub expires: i64,
    pub created: i64,
}

#[derive(Default, Serialize, Deserialize)]
pub struct Accounts {
    #[serde(default)]
    pub list: Vec<Account>,
    #[serde(default)]
    pub invites: Vec<Invite>,
    /// cuisines que leur titulaire laisse voir aux autres comptes (« principale » ou id du compte)
    #[serde(default)]
    pub partages: Vec<String>,
    #[serde(skip)]
    file: PathBuf,
}

pub fn hex(b: &[u8]) -> String {
    b.iter().map(|x| format!("{x:02x}")).collect()
}

pub fn sha_hex(s: &str) -> String {
    hex(&Sha256::digest(s.as_bytes()))
}

pub fn random_hex(n: usize) -> String {
    let mut b = vec![0u8; n];
    getrandom::getrandom(&mut b).expect("générateur aléatoire indisponible");
    hex(&b)
}

pub fn hash_password(pw: &str) -> String {
    let mut salt = [0u8; 16];
    getrandom::getrandom(&mut salt).expect("générateur aléatoire indisponible");
    let salt = SaltString::encode_b64(&salt).expect("sel");
    Argon2::default().hash_password(pw.as_bytes(), &salt).expect("argon2").to_string()
}

pub fn check_password(pw: &str, hash: &str) -> bool {
    PasswordHash::new(hash).map(|h| Argon2::default().verify_password(pw.as_bytes(), &h).is_ok()).unwrap_or(false)
}

pub fn valid_role(r: &str) -> bool {
    r == OWNER || r == MEMBER || r == READER
}

/// Nom : 2 à 40 caractères, lettres, chiffres, espaces et « - _ . ' ».
pub fn clean_name(n: &str) -> Result<String, &'static str> {
    let n: String = n.split_whitespace().collect::<Vec<_>>().join(" ");
    let len = n.chars().count();
    if !(2..=40).contains(&len) {
        return Err("Le nom doit faire de 2 à 40 caractères.");
    }
    if !n.chars().all(|c| c.is_alphanumeric() || " -_.'’".contains(c)) {
        return Err("Le nom ne peut contenir que des lettres, des chiffres, des espaces et - _ . '");
    }
    Ok(n)
}

pub fn check_new_password(pw: &str) -> Result<(), &'static str> {
    let len = pw.chars().count();
    if len < 8 {
        return Err("Le mot de passe doit faire au moins 8 caractères.");
    }
    if len > 200 {
        return Err("Mot de passe trop long.");
    }
    Ok(())
}

impl Accounts {
    pub fn load(dir: &Path) -> Accounts {
        let file = dir.join("comptes.json");
        let mut a: Accounts = std::fs::read(&file).ok().and_then(|b| serde_json::from_slice(&b).ok()).unwrap_or_default();
        a.file = file;
        // photos de profil : dossier à part (avant : mêlées aux photos de recettes, que la synchro peut écrire et effacer)
        let new_dir = dir.join("photos-comptes");
        let _ = std::fs::create_dir_all(&new_dir);
        if let Ok(rd) = std::fs::read_dir(dir.join("photos")) {
            for e in rd.flatten() {
                let n = e.file_name().to_string_lossy().to_string();
                if let Some(id) = n.strip_prefix("compte-").and_then(|x| x.strip_suffix(".img")) {
                    let dst = new_dir.join(format!("{id}.img"));
                    if !dst.exists() {
                        let _ = std::fs::rename(e.path(), &dst);
                    }
                }
            }
        }
        a
    }

    pub fn save(&self) {
        if let Ok(b) = serde_json::to_vec(self) {
            let _ = crate::store::write_atomic(&self.file, &b);
        }
    }

    pub fn get(&self, id: &str) -> Option<&Account> {
        self.list.iter().find(|a| a.id == id)
    }

    pub fn by_name(&self, name: &str) -> Option<&Account> {
        let n = name.trim().to_lowercase();
        self.list.iter().find(|a| a.name.to_lowercase() == n)
    }

    pub fn owners(&self) -> usize {
        self.list.iter().filter(|a| a.role == OWNER).count()
    }

    pub fn create(&mut self, name: &str, pw: &str, role: &str, now: i64) -> Result<Account, &'static str> {
        let name = clean_name(name)?;
        check_new_password(pw)?;
        if !valid_role(role) {
            return Err("Rôle inconnu.");
        }
        if self.by_name(&name).is_some() {
            return Err("Ce nom est déjà pris.");
        }
        if self.list.len() >= 50 {
            return Err("50 comptes au plus.");
        }
        let a = Account { id: random_hex(8), name, hash: hash_password(pw), role: role.into(), photo: false, created: now };
        self.list.push(a.clone());
        self.save();
        Ok(a)
    }

    /// Vérifie nom et mot de passe. Le calcul est fait même si le nom n'existe pas (même durée dans les deux cas).
    pub fn login(&self, name: &str, pw: &str) -> Option<Account> {
        match self.by_name(name) {
            Some(a) if check_password(pw, &a.hash) => Some(a.clone()),
            Some(_) => None,
            None => {
                static DUMMY: std::sync::OnceLock<String> = std::sync::OnceLock::new();
                let _ = check_password(pw, DUMMY.get_or_init(|| hash_password("comparaison")));
                None
            }
        }
    }

    pub fn invite(&mut self, role: &str, now: i64) -> Result<String, &'static str> {
        if role != MEMBER && role != READER {
            return Err("Rôle d'invitation inconnu.");
        }
        self.invites.retain(|i| i.expires > now);
        if self.invites.len() >= 20 {
            return Err("20 invitations en attente au plus.");
        }
        let token = random_hex(24);
        self.invites.push(Invite { hash: sha_hex(&token), role: role.into(), expires: now + INVITE_DAYS * 86_400_000, created: now });
        self.save();
        Ok(token)
    }

    pub fn find_invite(&self, token: &str, now: i64) -> Option<&Invite> {
        if token.len() != 48 || !token.chars().all(|c| c.is_ascii_hexdigit()) {
            return None;
        }
        let h = sha_hex(token);
        self.invites.iter().find(|i| i.hash == h && i.expires > now)
    }

    /// Inscription avec une invitation : le jeton est consommé seulement si le compte est créé.
    pub fn join(&mut self, token: &str, name: &str, pw: &str, now: i64) -> Result<Account, &'static str> {
        let inv = self.find_invite(token, now).cloned().ok_or("Invitation inconnue, déjà utilisée ou expirée.")?;
        let a = self.create(name, pw, &inv.role, now)?;
        self.invites.retain(|i| i.hash != inv.hash);
        self.save();
        Ok(a)
    }

    pub fn is_shared(&self, kitchen: &str) -> bool {
        self.partages.iter().any(|k| k == kitchen)
    }

    pub fn set_shared(&mut self, kitchen: &str, on: bool) {
        self.partages.retain(|k| k != kitchen);
        if on {
            self.partages.push(kitchen.to_string());
        }
        self.save();
    }

    pub fn photo_path(&self, id: &str) -> PathBuf {
        self.file.with_file_name("photos-comptes").join(format!("{id}.img"))
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn comptes_et_invitations() {
        let dir = std::env::temp_dir().join(format!("af-comptes-{}", std::process::id()));
        let _ = std::fs::remove_dir_all(&dir);
        std::fs::create_dir_all(dir.join("photos")).unwrap();
        let mut a = Accounts::load(&dir);
        let owner = a.create("  Cédric  ", "motdepasse1", OWNER, 1).unwrap();
        assert_eq!(owner.name, "Cédric");
        assert!(owner.hash.starts_with("$argon2id$"));
        assert_eq!(a.create("cédric", "motdepasse2", MEMBER, 1).err(), Some("Ce nom est déjà pris."));
        assert!(a.create("Al", "court", MEMBER, 1).is_err());
        assert!(a.create("<script>", "motdepasse1", MEMBER, 1).is_err());
        assert!(a.login("CÉDRIC", "motdepasse1").is_some());
        assert!(a.login("Cédric", "mauvais!!").is_none());
        assert!(a.login("Personne", "motdepasse1").is_none());
        let t = a.invite(READER, 10).unwrap();
        assert!(a.invite(OWNER, 10).is_err(), "pas d'invitation de propriétaire");
        assert_eq!(a.find_invite(&t, 10).unwrap().role, READER);
        assert!(a.find_invite(&t, 10 + 8 * 86_400_000).is_none(), "expirée après 7 jours");
        assert!(a.join(&t, "Cédric", "motdepasse9", 11).is_err(), "nom pris : invitation gardée");
        let m = a.join(&t, "Maman", "motdepasse9", 11).unwrap();
        assert_eq!(m.role, READER);
        assert!(a.join(&t, "Papa", "motdepasse9", 12).is_err(), "usage unique");
        // relu depuis le disque
        let b = Accounts::load(&dir);
        assert_eq!(b.list.len(), 2);
        assert!(!std::fs::read_to_string(dir.join("comptes.json")).unwrap().contains(&t), "jeton jamais enregistré");
        let _ = std::fs::remove_dir_all(&dir);
    }
}
