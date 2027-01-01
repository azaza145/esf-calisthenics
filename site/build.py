#!/usr/bin/env python3
"""Builds the website: build.py <output folder> [--maroc].

The home page, terms and refunds are in site/pages. The privacy policy and the page about deleting
an account are made from docs/, so that the website always says the same as the app.
"""
import html, json, pathlib, re, shutil, sys
from urllib.parse import quote

SITE = pathlib.Path(__file__).parent
DOCS = SITE.parent / "docs"
OUT = pathlib.Path(sys.argv[1])
URL = "https://azaza145.github.io/"  # the copy in the repository azaza145.github.io: Paddle only accepts an address without a path
MAIL = re.search(r"[\w.+-]+@[\w-]+\.[\w.]*\w", (DOCS / "PRIVACY_POLICY.md").read_text()).group()
FORM = "https://forms.gle/pi5KbULYtg59gcBu9"  # the Google Form for feedback: feedback.html, which the app opens, then goes to it. Empty: that page offers an e-mail
PLAY = ""  # the app's address on Google Play, once it is public there: the big button then opens it
# Empty token: nothing can be bought, and the pages say so. "token" is the public client-side token of Paddle (never the API key).
SHOP = json.loads((SITE / "shop.json").read_text())
SELLING = bool(SHOP["token"])
# Sales in Morocco by bank transfer, codes made by hand (tools/unlock/sell.py). --maroc shows the page before it is open, to look at it.
MAROC = json.loads((SITE / "maroc.json").read_text())
MAROC_OPEN = MAROC["open"] or "--maroc" in sys.argv
assert not SHOP["token"] or re.match(r"(live|test)_", SHOP["token"]) and all(v.startswith("pri_") for v in SHOP["prices"].values())
COOKIES = "; Paddle's payment window, once you open it, can set its own" if SELLING else ""
CODES = "https://muoahdyuianulfnvbzvy.supabase.co/functions/v1/smooth-responder"  # the function "code": Supabase chose this address, a new name does not change it
LINKS = {"PRIVACY_POLICY.md": "privacy.html", "DELETE_ACCOUNT.md": "delete-account.html"}

PAGES = [  # file, source, title, what search engines show
    ("index.html", SITE / "pages/index.html", "ESF Calisthenics", "An Android app that tests your bodyweight strength, rates you like a chess player and helps you unlock 48 skills."),
    ("terms.html", SITE / "pages/terms.md", "Terms and conditions", "Terms of the ESF Calisthenics app and its plans."),
    ("refunds.html", SITE / "pages/refunds.md", "Refund policy", "Money back within 14 days of any payment."),
    ("code.html", SITE / "pages/code.html", "Your unlock code", "The unlock code of your plan."),
    ("privacy.html", DOCS / "PRIVACY_POLICY.md", "Privacy policy", "What the ESF Calisthenics app does with your information."),
    ("delete-account.html", DOCS / "DELETE_ACCOUNT.md", "Delete your board account", "How to delete an account of the worldwide board."),
]
if MAROC_OPEN:
    PAGES.append(("maroc.html", SITE / "pages/maroc.html", "Acheter au Maroc", "Payer une formule ESF Calisthenics par virement bancaire, en dirhams."))


def offers():
    rows = []
    for o in MAROC["plans"]:
        time = "1 an" if o["months"] == 12 else f"{o['months']} mois"
        rows.append(f'<label class="offer"><input type="radio" name="plan" value="{o["name"]}, {time}, {o["dh"]} DH"{"" if rows else " checked"}><b>{o["name"]}</b> {time} <b>{o["dh"]} DH</b></label>')
    return "".join(rows)


def big_button():
    if PLAY:
        return f'<a class="soon" href="{PLAY}">Get it on Google Play</a><small>For Android phones and tablets. Free, with no ads.</small>'
    ask = f"mailto:{MAIL}?subject=" + quote("I want to test ESF Calisthenics") + "&amp;body=" + quote(
        "Hello, I have an Android phone and I want to test the app.\n\nMy phone: \nThe Google account I use on Google Play: ")
    return (f'<a class="soon" href="{ask}">Test the app before everyone</a><small>Coming to Google Play for Android phones and tablets. Free, with no ads. '
            f'The button writes an e-mail to {MAIL}. We use your address only to invite you to the test.</small>')


def inline(text):
    text = html.escape(text, quote=False)
    text = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", lambda m: f'<a href="{LINKS.get(m[2], m[2])}">{m[1]}</a>', text)
    text = re.sub(r"\*\*(.+?)\*\*", r"<b>\1</b>", text)
    return re.sub(r"(?<!\w)_(.+?)_(?!\w)", r"<em>\1</em>", text)


def markdown(text):
    """Only what our own pages use: headings, lists of one level and paragraphs."""
    out, items = [], []
    def end():
        if items:
            out.append("<ul>" + "".join(f"<li>{i}</li>" for i in items) + "</ul>")
            items.clear()
    for line in text.splitlines():
        if line.startswith("- "):
            items.append(inline(line[2:]))
            continue
        end()
        if m := re.match(r"(#{1,3}) (.+)", line):
            out.append(f"<h{len(m[1])}>{inline(m[2])}</h{len(m[1])}>")
        elif line.strip():
            out.append(f"<p>{inline(line)}</p>")
    end()
    return "\n".join(out)


def page(file, source, title, about):
    # {{#open}} is shown once Paddle sells plans, {{#closed}} until then, {{#maroc}} once Morocco is open, {{#nothing}} while neither is.
    body = source.read_text()
    for name, shown in (("open", SELLING), ("closed", not SELLING), ("maroc", MAROC_OPEN), ("nothing", not SELLING and not MAROC_OPEN)):
        body = re.sub(r"\{\{#%s\}\}(.*?)\{\{/%s\}\}" % (name, name), r"\1" if shown else "", body, flags=re.S)
    assert "{{#" not in body and "{{/" not in body, source
    for key, value in {"TOKEN": SHOP["token"], "CODES": CODES, **SHOP["prices"]}.items():
        body = body.replace("{{%s}}" % key, value)
    if source.suffix == ".md":
        body = f'<main id="main" class="band text"><div class="in">{markdown(body)}</div></main>'
    name = title if file == "index.html" else f"{title} · ESF Calisthenics"
    address = URL + ("" if file == "index.html" else file)
    return f"""<!DOCTYPE html>
<html lang="{"fr" if file == "maroc.html" else "en"}"><head><meta charset="utf-8"><title>{name}</title>
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="description" content="{about}">
<link rel="canonical" href="{address}"><link rel="icon" href="img/icon.png"><link rel="stylesheet" href="style.css">
<meta property="og:title" content="{name}"><meta property="og:description" content="{about}"><meta property="og:url" content="{address}"><meta property="og:image" content="{URL}img/share.jpg">
</head><body><a class="skip" href="#main">Skip to the text</a>
<nav><a class="brand" href="index.html"><img src="img/icon.png" alt="">ESF Calisthenics</a><a href="index.html#app">The app</a><a href="index.html#plans">Plans</a><a href="terms.html">Terms</a><a href="refunds.html">Refunds</a><a href="privacy.html">Privacy</a></nav>
{body}
<footer><div class="in"><a href="terms.html">Terms</a><a href="refunds.html">Refund policy</a><a href="privacy.html">Privacy policy</a><a href="delete-account.html">Delete an account</a><a href="mailto:{MAIL}">{MAIL}</a>
<p>© 2026 ESF Calisthenics. Pictures show the app with a made-up athlete. This website sets no cookies and does not track you{COOKIES}. It is hosted by GitHub, which sees your IP address like any host. Not affiliated with any record organisation.</p></div></footer>
</body></html>
""".replace("{{BUTTON}}", big_button()).replace("{{OFFERS}}", offers()).replace("{{MAIL}}", MAIL)


def feedback():
    """Opened by the app, so without the menu: the app on Google Play must not lead to the plans."""
    assert not FORM or re.match(r"https://(forms\.gle|docs\.google\.com/forms)/[\w/?=&.-]+$", FORM)
    go = f'<meta http-equiv="refresh" content="0;url={html.escape(FORM)}">' if FORM else ""
    button = f'<a class="soon" href="{html.escape(FORM)}">Open the form</a>' if FORM else f'<a class="soon" href="mailto:{MAIL}?subject={quote("ESF: my feedback")}">Write to us</a>'
    return f"""<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><title>Feedback · ESF Calisthenics</title>
<meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex">{go}
<link rel="icon" href="img/icon.png"><link rel="stylesheet" href="style.css"></head>
<body><main class="band text"><div class="in"><h1>Help us improve</h1><p>What is broken in the app? What should we change or add?</p>{button}</div></main></body></html>
"""


OUT.mkdir(parents=True, exist_ok=True)
for p in PAGES:
    text = page(*p)
    for link in re.findall(r'(?:href|src)="([^":#]+?)(?:#[^"]*)?"', text):
        known = {q[0] for q in PAGES} | {"style.css", "shop.js", "maroc.js"}
        assert link in known or (SITE / link).is_file(), f"{p[0]}: {link} does not exist"
    (OUT / p[0]).write_text(text)
(OUT / "feedback.html").write_text(feedback())
for name in ("style.css", "shop.js") + (("maroc.js",) if MAROC_OPEN else ()):
    shutil.copy(SITE / name, OUT)
for folder in ("img", "font"):
    shutil.copytree(SITE / folder, OUT / folder, dirs_exist_ok=True)
