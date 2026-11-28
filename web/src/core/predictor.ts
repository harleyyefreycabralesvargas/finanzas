// Port de Categorizer.kt + Predictor.kt: sugiere categoría/concepto/nota por llave, comercio o valor.
import { OTHER_EXPENSE, OTHER_INCOME, OWN_TRANSFER } from "./defaults";
import { norm } from "./parser";
import type { Rule, Transaction, TxType } from "./types";

/** Clave estable de comercio: primeras 3 palabras en mayúscula sin tildes. */
export function merchantKey(merchant: string | null | undefined): string | null {
  if (!merchant || !merchant.trim()) return null;
  const words = norm(merchant).toUpperCase().replace(/[^A-Z0-9@ ]/g, " ").split(" ").filter(Boolean);
  const k = words.slice(0, 3).join(" ");
  return k.length >= 2 ? k : null;
}

const KEYWORDS: [string, string[]][] = [
  ["c-mercado", ["exito", "carulla", "jumbo", "olimpica", " d1 ", "tiendas d1", " ara ", "isimo", "makro", "pricesmart", "surtimax", "super", "mercado", "tiendas", "fruver", "colsubsidio", "zapatoca", "merkepaisa"]],
  ["c-comida", ["rappi", "ifood", "didi food", "mcdonald", "burger", "kfc", "frisby", "crepes", "corral", "juan valdez", "tostao", "starbucks", "domino", "papa john", "pizza", "restaurante", "rest ", "panaderia", "cafe", "subway", "wok", "presto", "sandwich", "helado", "oxxo"]],
  ["c-transporte", ["uber", "didi", "cabify", "indriver", "beat", "picap", "terpel", "primax", "esso", "texaco", "biomax", "mobil", "gasolina", "eds ", "parqueadero", "peaje", "transmilenio", "tullave", "metro de medellin", "civica", "sitp", "soat", "taxi"]],
  ["c-servicios", ["epm", "enel", "codensa", "vanti", "gas natural", "acueducto", "aguas", "air-e", "afinia", "celsia", "essa", "emcali", "triple a", "energia", "servicios publicos"]],
  ["c-celular", ["claro", "movistar", "tigo", "wom", "etb", "virgin", "une ", "internet", "recarga"]],
  ["c-suscripciones", ["netflix", "spotify", "disney", "hbo", "max ", "prime video", "amazon prime", "youtube", "apple.com", "icloud", "google", "anthropic", "claude", "openai", "chatgpt", "microsoft", "xbox", "playstation", "steam", "crunchyroll", "paramount", "deezer", "canva", "adobe"]],
  ["c-salud", ["farmatodo", "cruz verde", "drogueria", "farmacia", "pasteur", "locatel", "eps", "clinica", "hospital", "laboratorio", "colsanitas", "sura", "odontolog", "medic"]],
  ["c-entretenimiento", ["cine", "cinemark", "cinecolombia", "procinal", "tuboleta", "eticket", "bar ", "discoteca", "wplay", "rushbet", "betplay", "juego"]],
  ["c-personal", ["falabella", "zara", "h&m", "koaj", "arturo calle", "studio f", "adidas", "nike", "tennis", "peluqueria", "barberia", "spa", "flamingo", "pat primo", "totto"]],
  ["c-educacion", ["universidad", "colegio", "platzi", "udemy", "coursera", "libreria", "panamericana", "icetex", "matricula"]],
  ["c-deudas", ["tarjeta de credito", "pago tc", "credito", "cuota", "prestamo", "addi", "sistecredito"]],
  ["c-hogar", ["arriendo", "administracion", "homecenter", "easy", "ikea", "tugo", "jamar", "ferreteria"]],
];

export interface Suggestion { categoryId: string; conceptId: string | null; learned: boolean }

export function suggest(merchant: string | null, type: TxType, rules: Map<string, Rule>): Suggestion {
  if (type === "TRANSFER") return { categoryId: OWN_TRANSFER, conceptId: null, learned: false };
  const k = merchantKey(merchant);
  const r = k ? rules.get(k) : undefined;
  if (r) return { categoryId: r.categoryId, conceptId: r.conceptId, learned: true };
  if (type === "INCOME") return { categoryId: OTHER_INCOME, conceptId: null, learned: false };
  const m = " " + norm(merchant ?? "") + " ";
  for (const [cat, words] of KEYWORDS) if (words.some((w) => m.includes(w))) return { categoryId: cat, conceptId: null, learned: false };
  return { categoryId: OTHER_EXPENSE, conceptId: null, learned: false };
}

// ---------- Predicción por historial ----------

const LLAVE = /llave\s+(@?[\w.\-]+)/i;
const CUENTA = /(?:a la|a tu|a su)\s+(?:cuenta|cta)[^*#\d]{0,15}[*#]?\s*(\d{3,})/i;

/** Destino del dinero: "LLAVE:@3000000005", "CTA:5678". */
export function destination(raw: string | null, merchant: string | null): string | null {
  const text = [raw, merchant].filter(Boolean).join(" ");
  const l = LLAVE.exec(text);
  if (l) return "LLAVE:" + l[1].replace(/\.+$/, "").toLowerCase();
  const c = CUENTA.exec(text);
  return c ? "CTA:" + c[1] : null;
}

export const noteKey = (n: string | null | undefined) => n?.trim().toLowerCase().replace(/\s+/g, " ") || null;

export interface Prediction {
  categoryId: string;
  conceptId: string | null;
  note: string | null;
  type: TxType;
  score: number;
  times: number;
  reason: string;
}

const money = (v: number) => "$" + new Intl.NumberFormat("es-CO", { maximumFractionDigits: 0 }).format(v);

/** history = confirmados, más recientes primero. */
export function predict(tx: Transaction, history: Transaction[], limit = 4): Prediction[] {
  const dest = destination(tx.raw, tx.merchant);
  const mKey = merchantKey(tx.merchant);
  const acc = new Map<string, { score: number; times: number; reason: string; reasonScore: number; sample: Transaction }>();
  history.forEach((p, i) => {
    if (p.id === tx.id || !p.categoryId) return;
    let s = 0;
    let why = "";
    let whyScore = 0;
    const hit = (pts: number, label: string) => { s += pts; if (pts > whyScore) { whyScore = pts; why = label; } };
    if (dest && dest === destination(p.raw, p.merchant)) hit(12, "misma llave/cuenta");
    if (mKey && mKey === merchantKey(p.merchant)) hit(8, `a ${p.merchant}`);
    if (tx.amount > 0 && p.amount === tx.amount) hit(p.bank === tx.bank ? 4 : 3, `mismo valor ${money(p.amount)}`);
    else if (tx.amount > 0 && Math.abs(p.amount - tx.amount) <= tx.amount / 20) hit(1, "valor parecido");
    if (s === 0) return;
    if (p.type === tx.type || (tx.type !== "INCOME" && p.type === "EXPENSE")) s += 1;
    s += i < 50 ? 2 : i < 300 ? 1 : 0;
    const k = `${p.categoryId}|${p.conceptId ?? ""}|${noteKey(p.note) ?? ""}`;
    const a = acc.get(k) ?? { score: 0, times: 0, reason: why, reasonScore: whyScore, sample: p };
    a.score += s;
    a.times++;
    if (whyScore > a.reasonScore) { a.reason = why; a.reasonScore = whyScore; }
    acc.set(k, a);
  });
  return [...acc.values()]
    .sort((x, y) => y.score - x.score)
    .slice(0, limit)
    .map((a) => ({
      categoryId: a.sample.categoryId!,
      conceptId: a.sample.conceptId,
      note: a.sample.note?.trim() || null,
      type: a.sample.type,
      score: a.score,
      times: a.times,
      reason: (a.times > 1 ? `${a.times} veces · ` : "") + a.reason,
    }));
}
