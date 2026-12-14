#!/usr/bin/env python3
"""Synchronisation appli ↔ site, de bout en bout : un faux téléphone fait exactement ce que fait Sync.java
(mêmes fichiers, même JSON, mêmes photos) contre le vrai serveur.

    python3 tests/test_synchro.py http://127.0.0.1:8450 code-essai-123
"""
import json
import os
import shutil
import sys
import tempfile
import urllib.error
import urllib.request

BASE, CODE = sys.argv[1], sys.argv[2]
FILES = ["recipes", "list", "dishes", "cookings", "journal", "week"]
JPG = bytes([0xFF, 0xD8, 0xFF, 0xE0]) + b"photo-du-telephone" * 4
ok = 0


def check(cond, msg):
    global ok
    if not cond:
        raise SystemExit("ÉCHEC : " + msg)
    ok += 1


def http(method, path, data=None, ctype=None, code=CODE, site=False):
    h = {"X-Fourneaux-Code": code} if not site else {"X-Fourneaux-Code": code, "X-Fourneaux": "1"}
    if ctype:
        h["Content-Type"] = ctype
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
    try:
        r = urllib.request.urlopen(req, timeout=30)
        return r.status, r.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()


class Phone:
    """Le dossier de l'appli (getFilesDir) et sa synchronisation, comme Sync.java."""

    def __init__(self):
        self.dir = tempfile.mkdtemp(prefix="telephone-")
        os.makedirs(os.path.join(self.dir, "photos"))

    def read(self, f):
        p = os.path.join(self.dir, f)
        return open(p, encoding="utf-8").read() if os.path.exists(p) else None

    def write(self, f, s):
        open(os.path.join(self.dir, f), "w", encoding="utf-8").write(s)

    def get(self, f, default):
        s = self.read(f + ".json")
        return json.loads(s) if s else default

    def put(self, f, v):
        self.write(f + ".json", json.dumps(v, ensure_ascii=False))

    def photo(self, n):
        return os.path.join(self.dir, "photos", n)

    def sync(self, code=CODE):
        raw = {f: self.read(f + ".json") for f in FILES}
        local = {f: (json.loads(raw[f]) if raw[f] else (None if f == "week" else [])) for f in FILES}
        base = json.loads(self.read("sync_base.json") or "{}")
        s, b = http("POST", "/api/synchro", json.dumps({"base": base, "local": local}).encode(), "application/json", code)
        if s != 200:
            return s
        m = json.loads(b)
        for n in m.get("missingPhotos", []):
            if os.path.exists(self.photo(n)):
                http("PUT", "/api/photo-fichier/" + n, open(self.photo(n), "rb").read(), "application/octet-stream", code)
        for r in m["recipes"]:
            n = os.path.basename(r.get("photo", ""))
            if n and not os.path.exists(self.photo(n)):
                s2, img = http("GET", "/photos/" + n, code=code)
                if s2 == 200:
                    open(self.photo(n), "wb").write(img)
        mine = []
        keep = set()
        for r in m["recipes"]:
            r = dict(r)
            n = os.path.basename(r.get("photo", ""))
            r["photo"] = self.photo(n) if n else ""
            if n:
                keep.add(n)
            mine.append(r)
        self.put("recipes", mine)
        for f in FILES[1:]:
            self.put(f, m[f])
        self.write("sync_base.json", json.dumps({f: m[f] for f in FILES}, ensure_ascii=False))
        for r in json.loads(raw["recipes"] or "[]"):
            n = os.path.basename(r.get("photo", ""))
            if n and n not in keep and os.path.exists(self.photo(n)):
                os.remove(self.photo(n))
        return 200


def site():
    return json.loads(http("GET", "/api/tout", site=True)[1])


def recipe(i, name, photo=""):
    return {"id": i, "name": name, "servings": 4, "unit": "personnes", "fav": False, "lastUsed": 0, "uses": 0, "photo": photo,
            "source": "", "notes": "", "prep": 0, "cook": 0, "rest": 0, "group": "Plats", "tags": [],
            "ings": [{"q": 250, "u": "g", "n": "farine"}], "steps": ["Mélanger"]}


p = Phone()
try:
    # mauvais code
    check(p.sync(code="faux-code-123") == 401, "mauvais code refusé")

    # 1. Première synchro : le téléphone a des recettes (dont une avec photo), le site en a une autre
    open(p.photo("p1.jpg"), "wb").write(JPG)
    p.put("recipes", [recipe(1001, "Crêpes", p.photo("p1.jpg")), recipe(1002, "Chili")])
    p.put("list", [{"id": 5001, "q": 1, "u": "l", "n": "lait", "done": False}])
    p.put("dishes", [{"name": "Chili", "recipe": 1002, "last": 0}])
    p.put("week", {"start": 1765000000000, "dishes": ["Chili"]})
    s, b = http("PUT", "/api/recette", json.dumps({"id": 0, "name": "Tarte du site", "lines": ["3 pommes"], "steps": []}).encode(), "application/json", site=True)
    site_id = json.loads(b)["saved"]
    check(p.sync() == 200, "première synchro")
    names = sorted(r["name"] for r in site()["recipes"])
    check(names == ["Chili", "Crêpes", "Tarte du site"], "le site a tout")
    check(sorted(r["name"] for r in p.get("recipes", [])) == names, "le téléphone a tout")
    s, img = http("GET", "/photos/p1.jpg", site=True)
    check(s == 200 and img == JPG, "photo du téléphone envoyée au site")
    check([r for r in p.get("recipes", []) if r["name"] == "Crêpes"][0]["photo"] == p.photo("p1.jpg"), "chemin de photo du téléphone gardé")
    check(site()["week"]["dishes"] == ["Chili"], "menu de la semaine envoyé")
    check(len(p.get("cookings", [])) == 13, "cuissons de base reçues")

    # 2. Rien ne change : deuxième synchro identique
    before = {f: p.read(f + ".json") for f in FILES}
    check(p.sync() == 200, "deuxième synchro")
    check(sorted(r["name"] for r in site()["recipes"]) == names, "rien ne bouge")

    # 3. Changements des deux côtés
    rs = p.get("recipes", [])
    rs = [r for r in rs if r["name"] != "Chili"]                      # supprimée sur le téléphone
    for r in rs:
        if r["name"] == "Crêpes":
            r["notes"] = "Avec du rhum"                                   # modifiée sur le téléphone
    p.put("recipes", rs)
    it = p.get("list", [])
    it[0]["done"] = True
    p.put("list", it)
    http("PUT", "/api/recette", json.dumps({"id": site_id, "name": "Tarte du site", "lines": ["4 pommes"], "steps": ["Cuire 30 min."]}).encode(),
         "application/json", site=True)                                  # modifiée sur le site
    http("POST", "/api/courses/ajout", json.dumps({"lines": ["2 citrons"]}).encode(), "application/json", site=True)
    check(p.sync() == 200, "synchro après changements")
    srv = {r["name"]: r for r in site()["recipes"]}
    tel = {r["name"]: r for r in p.get("recipes", [])}
    check("Chili" not in srv and "Chili" not in tel, "suppression du téléphone reportée sur le site")
    check(srv["Crêpes"]["notes"] == "Avec du rhum", "modification du téléphone reçue par le site")
    check(tel["Tarte du site"]["ings"][0]["q"] == 4 and tel["Tarte du site"]["steps"] == ["Cuire 30 min."], "modification du site reçue par le téléphone")
    lst = {i["n"]: i for i in p.get("list", [])}
    check(lst["lait"]["done"] is True and "citrons" in lst, "courses des deux côtés")

    # 4. Photo ajoutée sur le site → reçue par le téléphone ; recette supprimée sur le site → photo effacée du téléphone
    png = open(os.path.join(os.path.dirname(__file__), "..", "web", "icone-192.png"), "rb").read()
    s, b = http("PUT", f"/api/photo/{site_id}", png, "application/octet-stream", site=True)
    check(p.sync() == 200, "synchro photo du site")
    t = [r for r in p.get("recipes", []) if r["id"] == site_id][0]
    check(os.path.exists(t["photo"]) and open(t["photo"], "rb").read() == png, "photo du site reçue par le téléphone")
    http("DELETE", "/api/recette/1001", site=True)
    check(p.sync() == 200, "synchro suppression du site")
    check(all(r["id"] != 1001 for r in p.get("recipes", [])), "recette supprimée sur le site, supprimée sur le téléphone")
    check(not os.path.exists(p.photo("p1.jpg")), "sa photo effacée du téléphone")

    # 5. Conflit : même recette modifiée des deux côtés → le téléphone gagne
    rs = p.get("recipes", [])
    rs[0]["name"] = "Tarte (téléphone)"
    p.put("recipes", rs)
    http("PUT", "/api/recette", json.dumps({"id": site_id, "name": "Tarte (site)", "lines": ["4 pommes"], "steps": []}).encode(), "application/json", site=True)
    check(p.sync() == 200, "synchro conflit")
    check([r["name"] for r in site()["recipes"] if r["id"] == site_id] == ["Tarte (téléphone)"], "conflit : le téléphone gagne")

    # 5 bis. Appli d'avant la 0.13 (sans champ « video ») : le lien vidéo mis sur le site n'est pas effacé
    http("PUT", "/api/recette", json.dumps({"id": site_id, "name": "Tarte (téléphone)", "video": "https://youtu.be/tarte", "lines": ["4 pommes"], "steps": []}).encode(),
         "application/json", site=True)
    check(p.sync() == 200, "synchro du lien vidéo")
    rs = p.get("recipes", [])
    for r in rs:
        r.pop("video", None)
    p.put("recipes", rs)
    base = json.loads(p.read("sync_base.json"))
    for r in base["recipes"]:
        r.pop("video", None)
    p.write("sync_base.json", json.dumps(base))
    check(p.sync() == 200, "synchro d'une ancienne appli")
    check([r["video"] for r in site()["recipes"] if r["id"] == site_id] == ["https://youtu.be/tarte"], "lien vidéo gardé malgré une ancienne appli")

    # 6. Données piégées venant du téléphone : nettoyées
    rs = p.get("recipes", [])
    rs.append({"id": 9, "name": "Piège", "photo": "../../etc/passwd", "source": "javascript:alert(1)", "servings": 5000})
    p.put("recipes", rs)
    check(p.sync() == 200, "synchro données piégées")
    pg = [r for r in site()["recipes"] if r["id"] == 9][0]
    check(pg["photo"] == "photos/passwd" and pg["source"] == "" and pg["servings"] == 99, "recette piégée nettoyée")
    check(http("PUT", "/api/photo-fichier/passwd", b"pas une image")[0] == 400, "faux fichier refusé")
    check(http("PUT", "/api/photo-fichier/..%2Fx.jpg", JPG)[0] == 400, "nom de photo piégé refusé")
    check(http("PUT", "/api/photo-fichier/inconnue.jpg", JPG)[0] == 404, "photo qu'aucune recette n'utilise refusée")
    # relecture indépendante : une liste absente ne doit rien effacer ; un élément illisible refuse tout
    s, avant = http("GET", "/api/tout"); avant = json.loads(avant)
    n = len(avant["recipes"])
    check(n > 0, "des recettes avant le test")
    s, r = http("POST", "/api/synchro", json.dumps({"base": {}, "local": {"list": []}}).encode(), "application/json"); r = json.loads(r)
    check(s == 200 and len(r["recipes"]) == n, "synchro sans « recipes » : rien d'effacé")
    piege = {"base": {}, "local": {"recipes": [dict(avant["recipes"][0], servings=4.0)]}}
    s, r = http("POST", "/api/synchro", json.dumps(piege).encode(), "application/json"); r = json.loads(r)
    check(s == 400 and "illisible" in r["erreur"], "élément illisible : synchro refusée")
    s, apres = http("GET", "/api/tout"); apres = json.loads(apres)
    check(len(apres["recipes"]) == n, "rien d'effacé après un refus")
    check(http("PUT", "/api/photo-fichier/compte-abc.img", JPG)[0] == 400, "nom de photo de compte refusé")
finally:
    shutil.rmtree(p.dir, ignore_errors=True)

print(f"{ok} contrôles de synchronisation OK")
