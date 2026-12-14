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

print(f"{ok} contrôles des comptes OK")
