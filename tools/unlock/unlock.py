#!/usr/bin/env python3
"""Makes the unlock codes of the paid plans. Runs on the seller's own computer, never on GitHub.

  pip install cryptography
  python unlock.py key                                                       once: makes seller-key.pem, prints the line for keystore.properties
  python unlock.py code --plan ultra --months 1 --passport ESF-GFKY-BQXP --order 1042

seller-key.pem makes codes for everybody: keep it out of Git (it is ignored) and keep a copy away from the computer.
The passport number is what the buyer sees in the app under Hub, Athlete passport.
"""
import argparse
import base64
import os
import re
import sys
import time
from urllib.parse import quote

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

PLANS = {"pro": "esf_pro", "ultra": "esf_ultra", "pass": "esf_organizer_pass"}
PASSPORT = r"ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}"
KEY = os.path.join(os.path.dirname(os.path.abspath(__file__)), "seller-key.pem")


def b64(data):
    return base64.urlsafe_b64encode(data).decode().rstrip("=")


def public(key):
    return b64(key.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo))


def make_key(path):
    if os.path.exists(path):
        sys.exit(f"{path} is already there. A new key would make every sold code useless.")
    key = ec.generate_private_key(ec.SECP256R1())
    with open(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "wb") as f:
        f.write(key.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    print(f"Wrote {path}. Keep it secret and keep a copy.\nPut this line in keystore.properties:\nunlockKey={public(key)}")


def make_code(key, plan, until, passport, order, now):
    if not re.fullmatch(PASSPORT, passport):
        sys.exit(f"{passport} is not a passport number (ESF-XXXX-XXXX).")
    fields = "!".join(quote(str(f), safe="") for f in (PLANS[plan], int(until), passport, order, int(now)))
    text = f"ESF1/U/{fields}"
    return f"{text}/{b64(key.sign(text.encode(), ec.ECDSA(hashes.SHA256())))}"


def end(months, now):
    """Two days more than paid, so that nobody loses access while a renewal is on its way."""
    return now + months * 31 * 86400 + 2 * 86400


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--key", default=KEY)
    sub = p.add_subparsers(dest="do", required=True)
    sub.add_parser("key")
    c = sub.add_parser("code")
    c.add_argument("--plan", choices=PLANS, required=True)
    c.add_argument("--months", type=int, required=True)
    c.add_argument("--passport", required=True)
    c.add_argument("--order", required=True, help="the order number, to find the sale again")
    a = p.parse_args()
    if a.do == "key":
        return make_key(a.key)
    if not 1 <= a.months <= 24:
        sys.exit("1 to 24 months: a code can't be taken back.")
    with open(a.key, "rb") as f:
        key = serialization.load_pem_private_key(f.read(), None)
    now = time.time()
    print(make_code(key, a.plan, end(a.months, now), a.passport.strip().upper(), a.order, now))


if __name__ == "__main__":
    main()
