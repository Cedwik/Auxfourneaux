#!/usr/bin/env python3
"""Comptes du site (comme NidPie), contre un serveur vide lancé à part.

    python3 tests/test_comptes.py http://127.0.0.1:8452 code-essai-123
"""
import http.cookiejar
import json
import sys
import urllib.error
import urllib.request

BASE, CODE = sys.argv[1], sys.argv[2]
ok = 0


def check(cond, msg):
    global ok
    if not cond:
        raise SystemExit("ÉCHEC : " + msg)
    ok += 1


class Browser:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))

    def call(self, method, path, body=None, raw=None, headers=None):
        h = {"X-Fourneaux": "1"}
        h.update(headers or {})
        data = raw
        if body is not None:
            data = json.dumps(body).encode()
            h["Content-Type"] = "application/json"
        req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
        try:
            r = self.op.open(req, timeout=30)
            b = r.read()
        except urllib.error.HTTPError as e:
            r, b = e, e.read()
        try:
            return r.status if hasattr(r, "status") else r.code, json.loads(b)
        except Exception:
            return r.status if hasattr(r, "status") else r.code, b


owner = Browser()
nohdr = urllib.request.Request(BASE + "/api/connexion", data=json.dumps({"code": CODE}).encode(), method="POST", headers={"Content-Type": "application/json"})
try:
    urllib.request.urlopen(nohdr, timeout=10); st = 200
except urllib.error.HTTPError as e:
    st = e.code
check(st == 403, "connexion sans l'en-tête X-Fourneaux refusée")
check(owner.call("POST", "/api/connexion", {"code": CODE})[0] == 200, "entrée par le code")
s, me = owner.call("GET", "/api/moi")
check(me["role"] == "proprietaire" and me["account"] is False and me["ownerAccountExists"] is False, "propriétaire sans compte")
png0 = open("web/icone-192.png", "rb").read()
check(me["photo"] is False, "pas encore de photo (code)")
check(owner.call("PUT", "/api/moi/photo", raw=png0)[0] == 200, "photo du propriétaire entré par le code")
check(owner.call("PUT", "/api/moi/photo", raw=b"<svg/>")[0] == 400, "fausse photo refusée (code)")
s, me = owner.call("GET", "/api/moi")
check(me["photo"] is True and me["id"] == "code", "photo signalée (code)")
s2, img = owner.call("GET", "/api/photo-compte/code")
check(s2 == 200 and img == png0, "photo du code affichée")
check(Browser().call("GET", "/api/photo-compte/code")[0] in (401, 403), "photo du code cachée aux inconnus")
check(owner.call("DELETE", "/api/moi/photo")[0] == 200, "photo du code retirée")
s, me = owner.call("GET", "/api/moi")
check(me["photo"] is False, "photo du code bien retirée")
check(owner.call("POST", "/api/moi/creer", {"nom": "Cédric", "mdp": "court"})[0] == 400, "mot de passe trop court")
check(owner.call("POST", "/api/moi/creer", {"nom": "Cédric", "mdp": "motdepasse-1"})[0] == 200, "compte de propriétaire créé")
s, me = owner.call("GET", "/api/moi")
check(me["account"] and me["name"] == "Cédric", "session reliée au compte")

# connexion par nom
b2 = Browser()
check(b2.call("POST", "/api/connexion", {"nom": "cédric", "mdp": "faux-mot-de-passe"})[0] == 401, "mauvais mot de passe")
check(b2.call("POST", "/api/connexion", {"nom": "CÉDRIC", "mdp": "motdepasse-1"})[0] == 200, "connexion par nom (sans majuscules)")

# invitations
s, j = owner.call("POST", "/api/invitations", {"role": "proprietaire"})
check(s == 400, "pas d'invitation de propriétaire")
s, j = owner.call("POST", "/api/invitations", {"role": "lecture"})
tok_lecture = j["jeton"]
s, j = owner.call("POST", "/api/invitations", {"role": "membre"})
tok_membre = j["jeton"]
s, inv = owner.call("GET", "/api/invitations")
check(len(inv["invitations"]) == 2 and tok_lecture not in json.dumps(inv), "invitations listées sans leur jeton")
anon = Browser()
check(anon.call("GET", "/api/invitation?jeton=" + tok_lecture) == (200, {"valide": True, "role": "lecture"}), "lien d'invitation valable")
check(anon.call("GET", "/api/invitation?jeton=" + "0" * 48)[0] == 404, "faux jeton")
check(anon.call("POST", "/api/inscription", {"jeton": tok_lecture, "nom": "cédric", "mdp": "motdepasse-2"})[0] == 400, "nom déjà pris")
check(anon.call("POST", "/api/inscription", {"jeton": tok_lecture, "nom": "Mamie", "mdp": "motdepasse-2"})[0] == 200, "inscription")
check(anon.call("POST", "/api/inscription", {"jeton": tok_lecture, "nom": "Papy", "mdp": "motdepasse-2"})[0] == 400, "invitation à usage unique")
s, me = anon.call("GET", "/api/moi")
check(me["name"] == "Mamie" and me["role"] == "lecture", "connecté après inscription")
# lecture seule
check(anon.call("GET", "/api/tout")[0] == 200, "lecture seule : peut regarder")
s, r = anon.call("POST", "/api/courses/ajout", {"lines": ["lait"]})
check(s == 403 and "regarder" in r["erreur"], "lecture seule : ne peut pas modifier")
check(anon.call("GET", "/api/comptes")[0] == 403, "lecture seule : pas de gestion des comptes")
check(anon.call("PUT", "/api/moi", {"nom": "Mamie Jo"})[0] == 200, "lecture seule : peut changer son nom")
png = open("web/icone-192.png", "rb").read()
check(anon.call("PUT", "/api/moi/photo", raw=png)[0] == 200, "photo de profil")
check(anon.call("PUT", "/api/moi/photo", raw=b"<svg/>")[0] == 400, "fausse photo refusée")
s, me = anon.call("GET", "/api/moi")
s2, img = owner.call("GET", "/api/photo-compte/" + me["id"])
check(s2 == 200 and img == png, "photo visible des autres")
# membre
mem = Browser()
check(mem.call("POST", "/api/inscription", {"jeton": tok_membre, "nom": "Lucie", "mdp": "motdepasse-3"})[0] == 200, "inscription membre")
check(mem.call("POST", "/api/courses/ajout", {"lines": ["lait"]})[0] == 200, "membre : peut modifier")
check(mem.call("POST", "/api/invitations", {"role": "membre"})[0] == 403, "membre : ne peut pas inviter")

# une cuisine par compte, partage et copie
s, d = owner.call("PUT", "/api/recette", {"id": 0, "name": "Gratin du chef", "lines": ["1 kg pommes de terre"], "steps": ["Cuire"]})
rid = d["saved"]
check(owner.call("PUT", "/api/photo/%d" % rid, raw=png)[0] == 200, "photo de la recette du propriétaire")
s, d = mem.call("PUT", "/api/recette", {"id": 0, "name": "Tarte de Lucie", "lines": ["1 pâte"], "steps": []})
check(s == 200, "membre : recette dans sa cuisine")
s, mine = mem.call("GET", "/api/tout")
s, main = owner.call("GET", "/api/tout")
check([r["name"] for r in mine["recipes"]] == ["Tarte de Lucie"], "membre : ne voit que sa cuisine")
check("Tarte de Lucie" not in json.dumps(main) and "lait" not in json.dumps(main["list"]), "propriétaire : ne voit pas la cuisine du membre")
s, k = mem.call("GET", "/api/cuisines")
check(k["cuisines"] == [] and k["partagee"] is False, "rien de partagé au départ")
check(mem.call("GET", "/api/cuisine/principale/recettes")[0] == 404, "cuisine pas partagée : fermée")
check(mem.call("POST", "/api/cuisine/principale/copier", {"id": rid})[0] == 404, "cuisine pas partagée : pas de copie")
s, photo_name = 0, main["recipes"][0]["photo"] if main["recipes"][0]["name"] == "Gratin du chef" else [r for r in main["recipes"] if r["name"] == "Gratin du chef"][0]["photo"]
check(mem.call("GET", "/" + photo_name + "?cuisine=principale")[0] == 404, "photo d'une cuisine pas partagée : fermée")
check(owner.call("PUT", "/api/cuisine/partage", {"partage": True})[0] == 200, "partager ses recettes")
s, k = mem.call("GET", "/api/cuisines")
check([x["id"] for x in k["cuisines"]] == ["principale"] and k["cuisines"][0]["nom"] == "Cédric", "cuisine partagée listée avec son nom")
s, o = mem.call("GET", "/api/cuisine/principale/recettes")
check(s == 200 and "Gratin du chef" in [r["name"] for r in o["recettes"]] and "recipes" not in o and "list" not in o and "journal" not in o, "recettes partagées, sans courses ni journal")
s, img = mem.call("GET", "/" + photo_name + "?cuisine=principale")
check(s == 200 and img == png, "photo d'une recette partagée")
s, c = mem.call("POST", "/api/cuisine/principale/copier", {"id": rid})
check(s == 200 and c["name"] == "Gratin du chef" and c["id"] != rid, "copier une recette chez soi")
s, mine = mem.call("GET", "/api/tout")
cp = [r for r in mine["recipes"] if r["id"] == c["id"]]
check(len(cp) == 1 and cp[0]["photo"].startswith("photos/r"), "copie avec sa photo")
s, img = mem.call("GET", "/" + cp[0]["photo"])
check(s == 200 and img == png, "photo copiée dans sa cuisine")
check(mem.call("POST", "/api/cuisine/principale/copier", {"id": 1})[0] == 404, "recette inconnue")
check(mem.call("GET", "/api/cuisine/" + "..%2F..%2Fetc" + "/recettes")[0] == 404, "chemin bizarre refusé")
check(mem.call("GET", "/" + photo_name + "?cuisine=../../etc")[0] == 404, "photo : cuisine bizarre refusée")
check(anon.call("POST", "/api/cuisine/principale/copier", {"id": rid})[0] == 403, "lecture seule : pas de copie")
check(anon.call("GET", "/api/cuisine/principale/recettes")[0] == 200, "lecture seule : peut regarder les recettes partagées")
check(anon.call("PUT", "/api/cuisine/partage", {"partage": True})[0] == 403, "lecture seule : rien à partager")
check(mem.call("PUT", "/api/cuisine/partage", {"partage": True})[0] == 200, "le membre partage aussi")
s, k = owner.call("GET", "/api/cuisines")
check([x["nom"] for x in k["cuisines"]] == ["Lucie"] and k["partagee"] is True, "le propriétaire voit la cuisine de Lucie")
s, o = owner.call("GET", "/api/cuisine/%s/recettes" % k["cuisines"][0]["id"])
check(s == 200 and "Tarte de Lucie" in [r["name"] for r in o["recettes"]], "recettes de Lucie visibles")
check(phone_ok := Browser().call("GET", "/api/tout", headers={"X-Fourneaux-Code": CODE})[1]["recipes"][0]["name"] == "Gratin du chef", "le téléphone reste sur la cuisine principale")
check(owner.call("PUT", "/api/cuisine/partage", {"partage": False})[0] == 200, "ne plus partager")
check(mem.call("GET", "/api/cuisine/principale/recettes")[0] == 404, "partage retiré : fermé")
lucie_id = k["cuisines"][0]["id"]

# gestion par le propriétaire
s, c = owner.call("GET", "/api/comptes")
ids = {a["name"]: a["id"] for a in c["comptes"]}
check(set(ids) == {"Cédric", "Mamie Jo", "Lucie"} and "hash" not in json.dumps(c), "liste des comptes sans empreintes")
check(owner.call("PUT", "/api/comptes/" + ids["Mamie Jo"], {"role": "membre"})[0] == 200, "changer un rôle")
check(anon.call("POST", "/api/courses/ajout", {"lines": ["oeufs"]})[0] == 200, "rôle relu tout de suite")
check(owner.call("PUT", "/api/comptes/" + ids["Cédric"], {"role": "membre"})[0] == 400, "garder un propriétaire")
check(owner.call("DELETE", "/api/comptes/" + ids["Cédric"])[0] == 400, "ne pas se retirer soi-même ici")
check(owner.call("DELETE", "/api/comptes/" + ids["Lucie"])[0] == 200, "retirer un compte")
check(mem.call("GET", "/api/tout")[0] == 401, "sessions du compte retiré fermées")
s, k = owner.call("GET", "/api/cuisines")
check(k["cuisines"] == [], "cuisine du compte retiré disparue")
check(owner.call("GET", "/api/cuisine/%s/recettes" % lucie_id)[0] == 404, "recettes du compte retiré inaccessibles")

# mot de passe : changer ferme les autres sessions
check(owner.call("PUT", "/api/moi", {"actuel": "faux", "mdp": "nouveau-mdp-1"})[0] == 400, "mot de passe actuel exigé")
check(owner.call("PUT", "/api/moi", {"actuel": "motdepasse-1", "mdp": "nouveau-mdp-1"})[0] == 200, "mot de passe changé")
check(b2.call("GET", "/api/tout")[0] == 401, "autres sessions fermées")
check(owner.call("GET", "/api/tout")[0] == 200, "session en cours gardée")
# suppression de son compte
check(anon.call("DELETE", "/api/moi", {"mdp": "faux"})[0] == 400, "suppression : mot de passe exigé")
check(anon.call("DELETE", "/api/moi", {"mdp": "motdepasse-2"})[0] == 200, "supprimer mon compte")
check(anon.call("GET", "/api/tout")[0] == 401, "déconnecté après suppression")
# l'appli (code) garde l'accès propriétaire
phone = Browser()
check(phone.call("GET", "/api/tout", headers={"X-Fourneaux-Code": CODE})[0] == 200, "le téléphone garde l'accès")
s, e = phone.call("GET", "/api/etat")
check("appliCode" in e, "état : numéro de version de l'appli")
s, apk = owner.call("GET", "/telecharger/Aux-Fourneaux.apk")
check(s == 200 and apk[:2] == b"PK", "appli téléchargeable une fois connecté")
check(Browser().call("GET", "/telecharger/Aux-Fourneaux.apk")[0] == 401, "appli refusée sans connexion")
# révision
s, r1 = owner.call("GET", "/api/rev")
owner.call("POST", "/api/courses/ajout", {"lines": ["sucre"]})
s, r2 = owner.call("GET", "/api/rev")
check(r2["rev"] > r1["rev"], "la révision augmente à chaque changement")

# fermer toutes les autres sessions
extra = Browser()
check(extra.call("POST", "/api/connexion", {"code": CODE})[0] == 200, "autre session par code")
check(mem.call("POST", "/api/sessions/fermer", {})[0] in (401, 403), "seul le propriétaire ferme les sessions")
s, j = owner.call("POST", "/api/sessions/fermer", {})
check(s == 200 and j["fermees"] >= 1, "sessions fermées")
check(extra.call("GET", "/api/tout")[0] == 401, "autres appareils déconnectés")
check(owner.call("GET", "/api/tout")[0] == 200, "la session en cours reste")
print(f"{ok} contrôles des comptes OK")
