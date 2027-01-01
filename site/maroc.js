// The order of a buyer in Morocco: writes an e-mail, sends nothing by itself.
const form = document.getElementById("order"), licence = document.getElementById("licence"), payer = document.getElementById("name");
const wrong = document.getElementById("wrong"), done = document.getElementById("done");

function order() {
  const number = licence.value.trim().toUpperCase(), name = payer.value.trim();
  wrong.textContent = "";
  for (const field of [licence, payer]) field.removeAttribute("aria-invalid");
  const fail = (field, text) => { wrong.textContent = text; field.setAttribute("aria-invalid", "true"); field.focus(); return null; };
  if (!/^ESF-[2-9A-HJ-NP-Z]{4}-[2-9A-HJ-NP-Z]{4}$/.test(number)) return fail(licence, "Ce numéro n'est pas complet. Il ressemble à ESF-GFKY-BQXP.");
  if (!name) return fail(payer, "Écris le nom du compte qui fera le virement.");
  const plan = form.elements.plan.value;
  return { subject: `Commande ${number}`, text: `Bonjour,\n\nJe veux acheter : ${plan}\nLicence : ${number}\nNom du compte qui paie : ${name}\n\nMerci de m'envoyer le RIB. J'ai lu les conditions de la page « Acheter au Maroc ».` };
}

form.addEventListener("submit", e => {
  e.preventDefault();
  const o = order();
  if (o) location.href = `mailto:${form.dataset.mail}?subject=${encodeURIComponent(o.subject)}&body=${encodeURIComponent(o.text.replace(/\n/g, "\r\n"))}`;
});
document.getElementById("copy").addEventListener("click", async () => {
  const o = order();
  if (!o) return;
  try { await navigator.clipboard.writeText(o.text); done.textContent = `Copié. Envoie-le à ${form.dataset.mail}.`; }
  catch { done.textContent = o.text; }
});
