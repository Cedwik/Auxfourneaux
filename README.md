# Aux Fourneaux

Site web et application sur la cuisine : recettes, repas tiré au sort, liste de courses, menu de la semaine, minuteurs de cuisson, mode cuisine pas à pas.

## Contenu du dépôt

| Dossier | Contenu |
|---|---|
| `serveur/` | Serveur du site, en Rust (données, connexion, import de recettes, sauvegardes) |
| `web/` | Le site (HTML, CSS, JavaScript, sans bibliothèque externe) |
| `android/` | L'appli Android (Java). La clé de signature n'est **pas** dans le dépôt. |
| `tests/` | Contrôles du serveur par HTTP |
| `zimaos-app.yaml` | Fichier d'installation pour ZimaOS |

## Installer le site sur le Zima

1. GitHub construit l'image `ghcr.io/cedwik/auxfourneaux:latest` à chaque envoi sur `main` (onglet **Actions**).
2. La première fois seulement : rendre le **paquet** public (Profil > Packages > auxfourneaux > Package settings > Change visibility). Le dépôt, lui, est déjà public.
3. Sur ZimaOS : App Store > Installer une application personnalisée > importer `zimaos-app.yaml`, puis remplacer `CHANGEZ-MOI` par un code d'au moins 8 caractères.
4. Ouvrir `http://<nom-du-zima-dans-tailscale>:18455` et entrer le code.

Le site n'est pas fait pour être ouvert sur Internet : on y accède par Tailscale. Les mises à jour arrivent toutes seules par Watchtower.

## Relier l'appli au site

Dans l'appli (0.10 et plus) : Paramètres > Site Aux Fourneaux, l'adresse du site (ex. `zima:18455`) et le même code. La synchronisation se fait toute seule à l'ouverture et à la fermeture de l'appli : recettes, photos, courses, plats habituels, cuissons, journal et menu de la semaine. Si une même chose a été modifiée des deux côtés, la version du téléphone l'emporte.

Le site lit et écrit aussi les sauvegardes de l'appli (`.zip`).

## Construire l'appli Android

```
KS_PASS=<mot de passe> KS_FILE=<chemin de la clé> SDK=<outils> android/build.sh
```

## Lancer le serveur en local

```
cd serveur && cargo build --release
FOURNEAUX_CODE=un-code-assez-long FOURNEAUX_DATA=/tmp/af FOURNEAUX_WEB=../web target/release/auxfourneaux-serveur
```
