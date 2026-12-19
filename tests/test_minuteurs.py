"""Minuteurs partagés (casque ↔ téléphone) : /api/minuteurs. Usage : test_minuteurs.py <adresse> <code>"""
import json, sys, time, urllib.error, urllib.request

BASE, CODE = sys.argv[1], sys.argv[2]
ok = 0


def check(cond, msg):
    global ok
    if not cond:
        print("ÉCHEC :", msg)
        sys.exit(1)
    ok += 1


def call(method, path, body=None, code=CODE, hdr=None):
    h = {"X-Fourneaux-Code": code}
    data = None
    if body is not None:
        data = json.dumps(body).encode(); h["Content-Type"] = "application/json"
    h.update(hdr or {})
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=h)
    try:
        r = urllib.request.urlopen(req, timeout=10); return r.status, json.loads(r.read() or b"null")
    except urllib.error.HTTPError as e:
        try: return e.code, json.loads(e.read() or b"null")
        except Exception: return e.code, None


s, r = call("GET", "/api/minuteurs")
check(s == 200 and r["minuteurs"] == [] and r["maintenant"] > 0, "liste vide au départ, avec l'heure du serveur")
# le casque lance un minuteur de 10 min
s, t = call("POST", "/api/minuteurs/a1b2c3d4e5f60708", {"nom": "Pâtes", "duree": 600, "etat": "tourne", "dans": 600000, "source": "casque"})
check(s == 200 and t["etat"] == "tourne" and 599000 <= t["dans"] <= 600000 and t["maj"] > 0, "lancé depuis le casque")
maj1 = t["maj"]
# le téléphone le voit
time.sleep(1.1)
s, r = call("GET", "/api/minuteurs")
m = r["minuteurs"][0]
check(m["id"] == "a1b2c3d4e5f60708" and m["nom"] == "Pâtes" and m["source"] == "casque" and 597000 < m["dans"] < 599500, "vu par le téléphone, temps qui baisse")
check(m["maj"] == maj1, "maj inchangée tant que rien ne change")
# le téléphone le met en pause
s, t = call("POST", "/api/minuteurs/a1b2c3d4e5f60708", {"nom": "Pâtes", "duree": 600, "etat": "pause", "reste": 590, "source": "telephone"})
check(s == 200 and t["etat"] == "pause" and t["reste"] == 590 and t["dans"] == 0 and t["maj"] > maj1, "mis en pause, maj augmente")
# il sonne
s, t = call("POST", "/api/minuteurs/a1b2c3d4e5f60708", {"nom": "Pâtes", "duree": 600, "etat": "sonne", "source": "telephone"})
check(s == 200 and t["etat"] == "sonne", "sonne")
# arrêté sur le casque : retiré
check(call("DELETE", "/api/minuteurs/a1b2c3d4e5f60708")[0] == 200, "arrêté")
check(call("GET", "/api/minuteurs")[1]["minuteurs"] == [], "plus rien")
check(call("DELETE", "/api/minuteurs/a1b2c3d4e5f60708")[0] == 200, "arrêter deux fois ne gêne pas")
# un appareil en retard ne peut pas faire revenir un minuteur arrêté ailleurs
check(call("POST", "/api/minuteurs/a1b2c3d4e5f60708", {"nom": "Pâtes", "duree": 600, "etat": "sonne", "source": "casque"})[0] == 410, "arrêté ailleurs : 410")
check(call("GET", "/api/minuteurs")[1]["minuteurs"] == [], "toujours rien après le 410")
# supprimer un identifiant jamais envoyé (annulé avant le premier envoi) : sans danger, et bloque son arrivée tardive
check(call("DELETE", "/api/minuteurs/f00df00df00df00d")[0] == 200, "suppression d'un inconnu")
check(call("POST", "/api/minuteurs/f00df00df00df00d", {"etat": "tourne", "dans": 1000})[0] == 410, "envoi tardif d'un annulé : 410")
# données piégées
for i, (path, body) in enumerate([
    ("/api/minuteurs/AB", {"etat": "pause"}),
    ("/api/minuteurs/ABCDEFGH", {"etat": "pause"}),
    ("/api/minuteurs/abcd1234", {"etat": "explose"}),
    ("/api/minuteurs/abcd1234", {"etat": "tourne"}),
    ("/api/minuteurs/abcd1234", {"etat": "tourne", "dans": -1}),
    ("/api/minuteurs/abcd1234", {"etat": "tourne", "dans": 10**15}),
    ("/api/minuteurs/abcd1234", {"etat": "pause", "reste": 10**9}),
    ("/api/minuteurs/abcd1234", {"etat": "pause", "duree": "dix"}),
]):
    check(call("POST", path, body)[0] in (400, 404), "refusé %d" % i)
check(call("DELETE", "/api/minuteurs/..%2Fx")[0] in (400, 404), "suppression : identifiant bizarre refusé")
s, t = call("POST", "/api/minuteurs/abcd1234", {"etat": "pause", "nom": "x" * 300 + "\u0007", "reste": 5})
check(s == 200 and len(t["nom"]) == 80 and t["source"] == "site", "nom coupé, source inconnue = site")
# limite de 30
for i in range(29):
    call("POST", "/api/minuteurs/zz%04d" % i, {"etat": "pause", "reste": 1})
check(call("POST", "/api/minuteurs/trop0001", {"etat": "pause", "reste": 1})[0] == 400, "31e minuteur refusé")
check(call("POST", "/api/minuteurs/abcd1234", {"etat": "pause", "reste": 9})[0] == 200, "modifier un existant reste possible")
# sans connexion
check(call("GET", "/api/minuteurs", code="mauvais-code")[0] == 401, "fermé sans le bon code")
print(f"{ok} contrôles des minuteurs partagés OK")
