#!/usr/bin/env python3
"""Contrôles du serveur par HTTP, contre un serveur lancé à part.

    FOURNEAUX_CODE=code-essai-123 FOURNEAUX_DATA=/tmp/afdata FOURNEAUX_WEB=web FOURNEAUX_TEST_RESEAU_LOCAL=1 \
        serveur/target/release/auxfourneaux-serveur &
    python3 -m http.server 8460 --bind 127.0.0.1 --directory tests/pages &
    python3 tests/test_serveur.py http://127.0.0.1:8450 code-essai-123
"""
import http.cookiejar
import io
import json
import sys
import urllib.error
import urllib.request
import zipfile

BASE, CODE = sys.argv[1], sys.argv[2]
ok = 0


def check(cond, msg):
    global ok
    if not cond:
        raise SystemExit("ÉCHEC : " + msg)
    ok += 1


jar = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))


def call(method, path, body=None, raw=None, headers=None, op=opener):
    h = {"X-Fourneaux": "1"}
    h.update(headers or {})
    data = None
    if raw is not None:
        data = raw
    elif body is not None:
        data = json.dumps(body).encode()
        h["Content-Type"] = "application/json"
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
    try:
        r = op.open(req, timeout=30)
        return r.status, r.read(), r.headers
    except urllib.error.HTTPError as e:
        return e.code, e.read(), e.headers


def j(method, path, body=None, **kw):
    s, b, h = call(method, path, body, **kw)
    try:
        return s, json.loads(b)
    except Exception:
        return s, b


# --- Accès ---
s, e = j("GET", "/api/etat")
check(s == 200 and e["connecte"] is False and e["version"] == 5, "état sans connexion")
check(call("GET", "/api/tout")[0] == 401, "données refusées sans connexion")
check(call("GET", "/photos/x.jpg")[0] == 401, "photos refusées sans connexion")
s, b, h = call("GET", "/")
check(s == 200 and b'data-version="5"' in b and b"__V__" not in b, "page marquée avec la version")
check("default-src 'self'" in h.get("Content-Security-Policy", ""), "politique de sécurité des contenus")
check(h.get("X-Frame-Options") == "DENY" and h.get("X-Content-Type-Options") == "nosniff", "en-têtes de sécurité")
check(call("GET", "/../serveur/Cargo.toml")[0] == 404, "pas de sortie du dossier web")
check(call("GET", "/.env")[0] == 404, "fichiers cachés refusés")
check(j("POST", "/api/connexion", {"code": "mauvais"})[0] == 401, "mauvais code refusé")
s, _ = j("POST", "/api/connexion", {"code": CODE})
check(s == 200, "connexion")
cookie = [c for c in jar if c.name == "af_session"][0]
check(len(cookie.value) == 64, "jeton de session long")
s, b, h = call("POST", "/api/deconnexion", {})  # vérifie juste l'en-tête de cookie à la reconnexion
s, _ = j("POST", "/api/connexion", {"code": CODE})
s, b, h = call("POST", "/api/connexion", {"code": CODE})
setc = h.get("Set-Cookie", "")
check("HttpOnly" in setc and "SameSite=Strict" in setc, "cookie HttpOnly et SameSite=Strict")
s, e = j("GET", "/api/etat")
check(e["connecte"] is True, "connecté")
# requête venue d'ailleurs : sans l'en-tête X-Fourneaux, refusée
req = urllib.request.Request(BASE + "/api/courses/vider", data=b'{"tout":true}', method="POST", headers={"Content-Type": "application/json"})
try:
    opener.open(req)
    check(False, "requête sans en-tête acceptée")
except urllib.error.HTTPError as ex:
    check(ex.code == 403, "requête sans en-tête X-Fourneaux refusée")
# le téléphone : code dans l'en-tête
anon = urllib.request.build_opener()
s, b, _ = call("GET", "/api/tout", headers={"X-Fourneaux-Code": CODE}, op=anon)
check(s == 200, "accès du téléphone par le code")
s, b, _ = call("GET", "/api/tout", headers={"X-Fourneaux-Code": "faux"}, op=anon)
check(s == 401, "mauvais code du téléphone refusé")

# --- Données de départ ---
s, d = j("GET", "/api/tout")
check(d["recipes"] == [] and d["dishes"] == [] and len(d["cookings"]) == 13, "départ vide, cuissons de base")
check(d["cookings"][0]["stirs"] == 3, "spaghetti : remuer 3 fois")

# --- Recettes ---
s, d = j("PUT", "/api/recette", {"id": 0, "name": "Crêpes <script>", "servings": 20, "unit": "crêpes", "group": "Desserts",
                                 "tags": ["Rapide", "#rapide"], "lines": ["250 g de farine", "4 œufs", "1/2 l lait", "sel"],
                                 "steps": ["Mélanger.", "Laisser reposer 1 h.", "Cuire 2 min par crêpe."], "source": "javascript:alert(1)"})
check(s == 200, "recette créée")
rid = d["saved"]
r = [x for x in d["recipes"] if x["id"] == rid][0]
check(r["name"] == "Crêpes <script>", "texte gardé tel quel (échappé à l'affichage)")
check(r["ings"][2] == {"q": 0.5, "u": "l", "n": "lait"}, "ingrédients lus par le serveur")
check(r["tags"] == ["rapide"], "tags nettoyés")
check(r["source"] == "", "lien javascript: refusé")
s, dv = j("PUT", "/api/recette", {"id": 0, "name": "Vidéo", "video": "https://youtu.be/abc", "lines": ["1 oeuf"], "steps": []})
check([x for x in dv["recipes"] if x["id"] == dv["saved"]][0]["video"] == "https://youtu.be/abc", "lien vidéo gardé")
s, dv = j("PUT", "/api/recette", {"id": dv["saved"], "name": "Vidéo", "video": "javascript:alert(1)", "lines": ["1 oeuf"], "steps": []})
check([x for x in dv["recipes"] if x["id"] == dv["saved"]][0]["video"] == "", "lien vidéo javascript: refusé")
j("DELETE", f"/api/recette/{dv['saved']}")
check(r["stepTimes"] == [0, 60, 2] and r["estimate"] == 62, "durées des étapes")
check(j("PUT", "/api/recette", {"id": 0, "name": "   "})[0] == 400, "nom obligatoire")
check(j("PUT", "/api/recette", {"id": 123, "name": "X"})[0] == 404, "recette inconnue")
s, d = j("POST", f"/api/recette/{rid}/favori", {"fav": True})
check([x for x in d["recipes"] if x["id"] == rid][0]["fav"] is True, "favori")
j("POST", f"/api/recette/{rid}/ouverte")
s, d = j("POST", f"/api/recette/{rid}/faite", {"stars": 9, "note": "Très bon"})
check(d["journal"][0]["stars"] == 5, "étoiles bornées")
s, d = j("PUT", "/api/recette", {"id": rid, "name": "Crêpes", "servings": 20, "unit": "crêpes", "lines": ["250 g farine"], "steps": []})
r = [x for x in d["recipes"] if x["id"] == rid][0]
check(r["fav"] is True and r["uses"] == 1, "modifier garde favori et historique")

# --- Photo ---
png = open("web/icone-192.png", "rb").read()
check(call("PUT", f"/api/photo/{rid}", raw=b"<svg onload=alert(1)>")[0] == 400, "faux fichier image refusé")
s, b, _ = call("PUT", f"/api/photo/{rid}", raw=png)
check(s == 200, "photo envoyée")
photo = json.loads(b)["photo"]
s, b, h = call("GET", "/" + photo)
check(s == 200 and h.get("Content-Type") == "image/png" and b == png, "photo servie")
check(call("GET", "/photos/..%2Frecipes.json")[0] == 404, "pas de sortie du dossier photos")

# --- Import ---
s, d = j("POST", "/api/import/lien", {"url": "Regarde : http://127.0.0.1:8460/tarte.html"})
check(s == 200 and d["draft"]["name"] == "Tarte aux pommes de mamy" and d["draft"]["servings"] == 6, "import par lien")
check(d["draft"]["image"].endswith("tarte.png"), "image de la page trouvée")
s, d2 = j("PUT", "/api/recette", {"id": 0, **{k: d["draft"][k] for k in ("name", "servings", "unit", "group", "tags", "steps", "notes", "source", "prep", "cook", "rest")},
                                  "lines": d["draft"]["ings"], "photoUrl": d["draft"]["image"]})
t = [x for x in d2["recipes"] if x["id"] == d2["saved"]][0]
check(t["photo"].startswith("photos/r") and "photoError" not in d2, "photo de la page téléchargée")
check(j("POST", "/api/import/lien", {"url": "file:///etc/passwd"})[0] == 400, "file:// refusé")
s, d = j("POST", "/api/import/lien", {"url": "http://127.0.0.1:8460/julie.html"})
check(s == 200 and d["draft"]["name"] == "La pizza traditionnelle d'Alba Pezzone" and len(d["draft"]["ings"]) == 8, "page sans schema.org (Julie Andrieu)")
check(j("POST", "/api/import/lien", {"url": "http://127.0.0.1:8460/inexistant"})[0] == 502, "page absente")
s, d = j("POST", "/api/import/texte", {"texte": "Omelette\n2 personnes\nIngrédients\n3 oeufs\n50 g jambon\nÉtapes\nBattre.\n=====\nRiz cantonais\nIngrédients\n200 g riz\n2 oeufs\n"})
check(s == 200 and len(d["drafts"]) == 2, "import de deux recettes en texte")
s, d = j("POST", "/api/import/plusieurs", {"drafts": d["drafts"]})
check(d == {"added": 2, "replaced": 0}, "deux recettes ajoutées")
s, d = j("POST", "/api/import/plusieurs", {"drafts": [{"name": "omelette", "ings": ["4 oeufs"]}]})
check(d == {"added": 0, "replaced": 1}, "même nom : mise à jour")
check(j("POST", "/api/import/texte", {"texte": "rien du tout"})[0] == 422, "texte sans recette")

# --- Courses ---
s, d = j("POST", "/api/courses/ajout", {"lines": ["200 g farine", "1 l lait", "lardons fumés"]})
s, d = j("POST", "/api/courses/ajout", {"lines": ["0,5 kg farine"]})
far = [x for x in d["list"] if x["n"] == "farine"][0]
check(far["q"] == 700 and far["u"] == "g" and far["rayon"] == "Épicerie", "fusion et rayon")
check([x for x in d["list"] if x["n"] == "lardons fumés"][0]["rayon"] == "Boucherie, poisson, charcuterie", "rayon boucherie")
s, d = j("POST", f"/api/courses/{far['id']}/cocher")
check([x for x in d["list"] if x["id"] == far["id"]][0]["done"], "cocher")
s, d = j("PUT", f"/api/courses/{far['id']}", {"line": "1 kg farine complète"})
check([x for x in d["list"] if x["id"] == far["id"]][0]["n"] == "farine complète", "modifier un article")
s, d = j("POST", "/api/courses/vider", {"tout": False})
check(all(not x["done"] for x in d["list"]) and len(d["list"]) == 2, "retirer les cochés")
s, d = j("POST", f"/api/recette/{rid}/courses", {"ings": [{"q": 125, "u": "g", "n": "farine"}]})
check(d["added"] == 1, "ingrédients d'une recette ajoutés")

# --- Plats, tirage, menu ---
s, d = j("PUT", "/api/plats", [{"name": "Crêpes", "recipe": rid, "last": 0}, {"name": "crêpes"}, {"name": "Chili"}, {"name": ""}])
check([x["name"] for x in d["dishes"]] == ["Crêpes", "Chili"], "plats : doublons et vides retirés")
s, d = j("POST", "/api/plats/tirage", {"exclude": ["Chili"]})
check(d["dish"]["name"] == "Crêpes", "tirage avec exclusion")
j("POST", "/api/plats/choisi", {"name": "Crêpes"})
s, d = j("POST", "/api/plats/tirage", {})
check(d["dish"]["name"] == "Chili", "plat choisi pas re-proposé")
s, d = j("POST", "/api/semaine/composer", {})
check(len(d["week"]["dishes"]) == 7, "menu de 7 jours")
s, d = j("POST", "/api/semaine/courses")
check(d["linked"] >= 1, "courses du menu")
s, d = j("GET", "/api/avec?q=oeufs%2C+jambon")
check(d["matches"][0]["name"] in ("Omelette", "omelette"), "avec ce que j'ai")
s, d = j("PUT", "/api/cuissons", [{"name": "Tagliatelles", "min": 9999, "note": "", "stirs": 50}])
check(d["cookings"] == [{"name": "Tagliatelles", "min": 600, "note": "", "stirs": 20}], "cuissons bornées")

# --- Réglages, référence ---
s, d = j("PUT", "/api/reglages", {"us": True, "shop": "Colruyt", "admin": True, "opts": {"voice": False}})
check(d["settings"]["us"] is True and "admin" not in d["settings"] and d["settings"]["opts"]["voice"] is False, "réglages filtrés")
s, d = j("GET", "/api/convertir?v=350&u=6&k=0")
check(d["text"] == "175 °C (thermostat 6)", "convertisseur")
s, d = j("GET", "/api/reference")
check(len(d["temps"]) == 5 and len(d["season"]) == 12, "référence")
check(len(d["tips"]) == 10 and all(len(t) == 2 for t in d["tips"]), "astuces")

# --- Sauvegarde ---
s, b, h = call("GET", "/api/sauvegarde")
check(s == 200 and h.get("Content-Type") == "application/zip", "sauvegarde téléchargée")
z = zipfile.ZipFile(io.BytesIO(b))
names = z.namelist()
check("recettes.json" in names and any(n.startswith("photos/") for n in names), "contenu de la sauvegarde")
check(len(json.loads(z.read("recettes.json"))) == 4, "4 recettes sauvegardées")
s, d = j("POST", "/api/sauvegarde", raw=b)
check(d == {"added": 0, "kept": 4}, "restaurer la même sauvegarde : rien en double")
evil = io.BytesIO()
with zipfile.ZipFile(evil, "w") as zz:
    zz.writestr("recettes.json", json.dumps([{"id": 7, "name": "Piège", "photo": "../../../etc/passwd", "source": "javascript:x"}]))
    zz.writestr("photos/../../evil.txt", "x")
s, d = j("POST", "/api/sauvegarde", raw=evil.getvalue())
check(d == {"added": 1, "kept": 0}, "sauvegarde piégée lue sans danger")
s, d = j("GET", "/api/tout")
p = [x for x in d["recipes"] if x["id"] == 7][0]
check(p["photo"] == "" and p["source"] == "", "chemins et liens piégés retirés")
check(j("POST", "/api/sauvegarde", raw=b"pas un zip")[0] == 400, "fichier qui n'est pas une sauvegarde")

# --- Suppression ---
s, d = j("DELETE", f"/api/recette/{rid}")
check(all(x["id"] != rid for x in d.get("recipes", [])) or s == 200, "recette supprimée")
check(call("GET", "/" + photo)[0] == 404, "photo supprimée avec la recette")
check(j("GET", "/api/inconnue")[0] == 404, "adresse inconnue")
# corps trop gros
check(call("POST", "/api/courses/ajout", raw=b"x" * (3 * 1024 * 1024), headers={"Content-Type": "application/json"})[0] == 413, "envoi trop gros refusé")

# --- Essais de code limités ---
other = urllib.request.build_opener()
codes = [call("POST", "/api/connexion", {"code": "faux%d" % i}, op=other)[0] for i in range(6)]
# un mauvais code du téléphone a déjà compté plus haut : le blocage arrive au 5e mauvais code au total
check(codes[0] == 401 and codes[-1] == 429 and codes.count(401) == 4, "blocage après 5 mauvais codes")
s, b, _ = call("GET", "/api/tout", headers={"X-Fourneaux-Code": CODE}, op=other)
check(s == 429, "même le bon code est refusé pendant le blocage")

print(f"{ok} contrôles OK")
