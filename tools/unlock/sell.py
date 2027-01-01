#!/usr/bin/env python3
"""Ventes au Maroc par virement : prépare les réponses aux acheteurs et crée les codes. Seulement sur le PC du vendeur.

  pip install cryptography
  python sell.py                  (ou : python sell.py --key C:\\chemin\\esf-unlock.pem)

Le RIB et le carnet des ventes restent dans le dossier esf-ventes de ton compte Windows, hors du dépôt.
"""
import argparse
import csv
import json
import re
import sys
import time
from pathlib import Path

from cryptography.hazmat.primitives import serialization

import unlock

OFFERS = json.loads((Path(__file__).resolve().parents[2] / "site/maroc.json").read_text(encoding="utf-8"))["plans"]
COLUMNS = ["numero", "date", "formule", "mois", "dirhams", "licence", "nom", "reference_virement", "fin", "code"]


def ask(question, good, problem):
    while True:
        answer = input(question + " ").strip()
        if good(answer):
            return answer
        print("  " + problem)


def order():
    for n, o in enumerate(OFFERS, 1):
        print(f"  {n}. {o['name']}, {o['months']} mois, {o['dh']} DH")
    offer = OFFERS[int(ask("Quelle formule ?", lambda a: a.isdecimal() and 1 <= int(a) <= len(OFFERS), "Écris un des numéros.")) - 1]
    licence = ask("Numéro de licence de l'acheteur ?", lambda a: re.fullmatch(unlock.PASSPORT, a.upper()), "Il ressemble à ESF-GFKY-BQXP.").upper()
    return offer, licence


def show(text):
    print(f"\n----- Message à envoyer -----\n{text}\n-----------------------------")


def answer(folder):
    offer, licence = order()
    file = folder / "rib.txt"
    if not file.exists():
        file.write_text("Nom : \nAdresse : \nBanque : \nRIB : \n", encoding="utf-8")
    bank = file.read_text(encoding="utf-8").strip()
    if re.search(r":\s*$", bank, re.M):
        return print(f"\nComplète d'abord ce fichier, une seule fois, puis recommence : {file}")
    show(f"Bonjour,\n\nMerci pour ta commande : {offer['name']}, {offer['months']} mois, {offer['dh']} DH.\n\n{bank}\n\nMotif du virement : {licence}\n\n"
         f"Ton virement doit arriver au plus tard le {time.strftime('%d/%m/%Y', time.localtime(time.time() + 7 * 86400))}. Après, la commande est annulée.\n"
         "Tu paies une seule fois, il n'y a pas de renouvellement. Tu reçois ton code au plus tard 48 heures après l'arrivée de l'argent, "
         "et tu peux être remboursé pendant 14 jours. Conditions : https://azaza145.github.io/maroc.html#conditions")


def sell(folder, key):
    offer, licence = order()
    print("\nRegarde ton compte dans l'application de ta banque. Une capture d'écran envoyée par l'acheteur ne suffit pas : elle peut être fausse.")
    if input(f"Les {offer['dh']} DH sont sur ton compte ? (oui/non) ").strip().lower() != "oui":
        return print("Pas de code pour le moment.")
    filled = (lambda a: a, "Écris quelque chose.")
    name = ask("Nom du compte qui a payé ?", *filled)
    reference = ask("Référence du virement ?", *filled)
    book = folder / "ventes.csv"
    rows = []
    if book.exists():
        with book.open(encoding="utf-8-sig", newline="") as f:
            rows = list(csv.DictReader(f, delimiter=";"))
    if any(r["reference_virement"] == reference for r in rows):
        return print("Cette référence est déjà dans le carnet : ce virement a déjà donné un code.")
    now = time.time()
    number, until = f"MA-{len(rows) + 1:04}", unlock.end(offer["months"], now)
    code = unlock.make_code(key, offer["id"], until, licence, number, now)
    last = time.strftime("%d/%m/%Y", time.localtime(until))
    new = not book.exists()
    with book.open("a", encoding="utf-8-sig" if new else "utf-8", newline="") as f:  # Excel needs the mark at the start for accents
        out = csv.writer(f, delimiter=";")
        if new:
            out.writerow(COLUMNS)
        out.writerow([number, time.strftime("%d/%m/%Y"), offer["name"], offer["months"], offer["dh"], licence, name, reference, last, code])
    show(f"Bonjour,\n\nTon virement est arrivé, merci. Voici ton code {offer['name']}, valable jusqu'au {last} pour la licence {licence} :\n\n{code}\n\n"
         f"Copie tout ce message, puis dans l'application : Hub, Plans, « Paste it ».\n\nCommande {number}. Tu peux être remboursé pendant 14 jours : réponds simplement à ce message.")
    print(f"Vente notée dans {book}")


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--key", type=Path, default=Path.home() / "esf-unlock.pem")
    p.add_argument("--folder", type=Path, default=Path.home() / "esf-ventes")
    a = p.parse_args()
    if not a.key.exists():
        sys.exit(f"Clé introuvable : {a.key}. Donne son adresse avec --key.")
    a.folder.mkdir(exist_ok=True)
    key = serialization.load_pem_private_key(a.key.read_bytes(), None)
    print("1. Répondre à une commande (envoyer le RIB)\n2. L'argent est arrivé (créer le code)")
    answer(a.folder) if ask("1 ou 2 ?", lambda x: x in ("1", "2"), "Écris 1 ou 2.") == "1" else sell(a.folder, key)


if __name__ == "__main__":
    main()
