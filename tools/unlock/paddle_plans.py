#!/usr/bin/env python3
"""Makes the three plans and their five prices in Paddle, once. Runs on the seller's own computer.

  python paddle_plans.py            reads the API key of Paddle from what you copied (it isn't shown or kept) and prints what goes into site/shop.json

The key needs these permissions: product.read, product.write, price.read, price.write. Delete it in Paddle afterwards.
A sandbox key (pdl_sdbx_...) makes them in the sandbox. Running it twice changes nothing: what is already there is used.
"""
import getpass
import json
import sys
import urllib.error
import urllib.request

PLANS = [  # mark read by server/supabase/functions/code, name, what the buyer reads, [(name in shop.json, price in cents, every)]
    ("esf_pro", "ESF Pro", "Training history, muscle pages, workout suggestions and Doc Kairo in the ESF Calisthenics app.", [("pro_month", 499, "month"), ("pro_year", 2999, "year")]),
    ("esf_ultra", "ESF Ultra", "Everything in ESF Pro, the athlete report as a PDF and the organizer tools.", [("ultra_month", 999, "month"), ("ultra_year", 5999, "year")]),
    ("esf_organizer_pass", "ESF Event Organizer Pass", "One phone counts and judges every athlete at your event.", [("pass_month", 499, "month")]),
]
TRIAL = {"esf_pro", "esf_ultra"}


def price_body(product, plan, cents, every):
    body = {
        "product_id": product, "name": "Monthly" if every == "month" else "Yearly", "description": f"{plan} {every}",
        "unit_price": {"amount": str(cents), "currency_code": "USD"}, "billing_cycle": {"interval": every, "frequency": 1},
        "quantity": {"minimum": 1, "maximum": 1}, "custom_data": {"esf_plan": plan},
    }
    if plan in TRIAL:
        body["trial_period"] = {"interval": "day", "frequency": 7}
    return body


def make(call):
    """[call] is (method, path, body) -> data. Gives {name in shop.json: price id}."""
    products = {p["custom_data"]["esf_plan"]: p["id"] for p in call("GET", "products?status=active&per_page=200", None) if (p.get("custom_data") or {}).get("esf_plan")}
    prices = {(p["custom_data"]["esf_plan"], (p.get("billing_cycle") or {}).get("interval")): p for p in call("GET", "prices?status=active&per_page=200", None) if (p.get("custom_data") or {}).get("esf_plan")}
    out = {}
    for plan, name, about, wanted in PLANS:
        product = products.get(plan) or call("POST", "products", {"name": name, "description": about, "tax_category": "standard", "custom_data": {"esf_plan": plan}})["id"]
        for key, cents, every in wanted:
            old = prices.get((plan, every))
            if old and old["unit_price"]["amount"] != str(cents):
                sys.exit(f"{name} by the {every} already costs {old['unit_price']['amount']} cents in Paddle, not {cents}. Archive that price first.")
            out[key] = old["id"] if old else call("POST", "prices", price_body(product, plan, cents, every))["id"]
    return out


def copied():
    """What was copied last. Pasting into a hidden question often fails in Windows, reading the clipboard doesn't."""
    try:
        import tkinter
        window = tkinter.Tk()
        window.withdraw()
        text = window.clipboard_get()
        window.destroy()
        return text.strip()
    except Exception:  # no window system, or nothing copied
        return ""


def ask_key():
    for _ in range(5):
        input("Copy the API key in Paddle now. Then come back here and only press Enter: ")
        key = copied() or getpass.getpass("The copied text can't be read here. Paste the key (it stays hidden): ").strip()
        if key.startswith("pdl_"):
            return key
        if key.startswith(("test_", "live_")):
            print("That is a client-side token. The API key is on the other tab of the same page and starts with pdl_.")
        else:
            print(f"What you copied is not an API key ({len(key)} letters). It starts with pdl_ and Paddle shows it only once, right after making it.")
    sys.exit("No key. Make a new one in Paddle and start again.")


def main():
    key = ask_key()
    base = "https://sandbox-api.paddle.com/" if key.startswith("pdl_sdbx_") else "https://api.paddle.com/"

    def call(method, path, body):
        r = urllib.request.Request(base + path, method=method, data=json.dumps(body).encode() if body else None, headers={"Authorization": f"Bearer {key}", "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(r, timeout=30) as answer:
                return json.load(answer)["data"]
        except urllib.error.HTTPError as e:
            sys.exit(f"Paddle said no ({e.code}): {e.read().decode()[:400]}")

    print("Send these lines to Claude. They are public, not secret:")
    print(json.dumps({"prices": make(call)}, indent=2))


if __name__ == "__main__":
    main()
