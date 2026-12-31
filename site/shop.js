// Buying a plan, and the page that shows its code. Paddle's own script is only loaded when somebody goes to the payment.
"use strict";
const at = (id) => document.getElementById(id);
const token = document.currentScript.dataset.token;

function saved(order) {
  try { if (order) localStorage.setItem("esf-order", order); return localStorage.getItem("esf-order") || ""; } catch { return order || ""; }
}

let ready;
function paddle() {
  return ready ||= new Promise((good, bad) => {
    const s = document.createElement("script");
    s.src = "https://cdn.paddle.com/paddle/v2/paddle.js";
    s.onerror = () => { ready = null; s.remove(); bad(); };
    s.onload = () => {
      if (token.startsWith("test_")) Paddle.Environment.set("sandbox");
      Paddle.Initialize({ token, eventCallback: (e) => {
        if (e.name !== "checkout.completed") return;
        saved(e.data.transaction_id);
        location.href = "code.html?order=" + encodeURIComponent(e.data.transaction_id);
      } });
      good();
    };
    document.head.append(s);
  });
}

if (at("who")) {
  let price;
  const box = at("licence"), wrong = at("wrong"), pay = at("pay");
  for (const b of document.querySelectorAll("[data-price]")) b.addEventListener("click", () => { price = b.dataset.price; wrong.textContent = ""; at("who").showModal(); });
  at("back").addEventListener("click", () => at("who").close());
  const go = async () => {
    const passport = box.value.trim().toUpperCase();
    if (!/^ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}$/.test(passport)) { wrong.textContent = "This is not a licence number. It looks like ESF-GFKY-BQXP."; box.focus(); return; }
    wrong.textContent = ""; pay.disabled = true;
    try {
      await paddle();
      at("who").close();
      Paddle.Checkout.open({ items: [{ priceId: price, quantity: 1 }], customData: { passport }, settings: { displayMode: "overlay", theme: "dark" } });
    } catch { wrong.textContent = "The payment page did not open. Check your internet or your ad blocker, then try again."; }
    pay.disabled = false;
  };
  pay.addEventListener("click", go);
  box.addEventListener("keydown", (e) => { if (e.key === "Enter") { e.preventDefault(); go(); } });
}

if (at("code")) {
  const order = saved(new URLSearchParams(location.search).get("order")), state = at("state");
  const look = async (tries) => {
    let status = 0, a = {};
    try { const r = await fetch(at("code").dataset.codes + "?order=" + encodeURIComponent(order)); status = r.status; a = await r.json(); } catch { /* no internet */ }
    if (status === 200) {
      const until = new Date(a.until).toLocaleDateString("en", { dateStyle: "long" });
      state.textContent = "Thank you! This code works until " + until + ". If your plan goes on, the app gets the next one by itself.";
      at("text").value = a.code; at("passport").textContent = a.passport; at("found").hidden = false;
    } else if (tries > 0 && (status === 409 || status === 0 || status >= 500)) {
      state.textContent = "Your payment is being confirmed. This takes a few seconds.";
      setTimeout(look, 3000, tries - 1);
    } else state.textContent = a.why || "The code can't be reached right now. Your payment is safe: open this page again in some minutes.";
  };
  if (order) { at("order").textContent = ": " + order; look(20); }
  else state.textContent = "Open this page from the link you kept after paying, or on the device you paid with.";
  at("copy").addEventListener("click", async () => {
    at("text").select();
    try { await navigator.clipboard.writeText(at("text").value); at("copy").textContent = "Copied"; } catch { at("copy").textContent = "Press copy on your keyboard"; }
  });
}
