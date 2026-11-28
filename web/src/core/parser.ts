// Port 1:1 de android/.../capture/Parser.kt. Si cambias uno, cambia el otro (las pruebas son las mismas).
import type { TxType } from "./types";

export interface Parsed {
  amount: number;
  type: TxType;
  bank: string;
  merchant: string | null;
  /** Fecha leída del propio mensaje, si la trae (ms). */
  occurredAt: number | null;
}

export const norm = (s: string) => s.normalize("NFD").replace(/\p{Mn}+/gu, "").toLowerCase();

const escape = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
/** Posición de la primera palabra que empieza con alguna clave ("\b" + clave), o null. */
function firstIndex(n: string, keys: string[]): number | null {
  let best: number | null = null;
  for (const k of keys) {
    const m = new RegExp("\\b" + escape(k)).exec(n);
    if (m && (best === null || m.index < best)) best = m.index;
  }
  return best;
}

// ---------- Filtros ----------

const OTP = [
  "no compartas", "codigo de verificacion", "es tu codigo", "clave dinamica", "codigo de seguridad",
  "tu clave", "codigo otp", "codigo de acceso", "token",
];
const ADS = [
  "aplica tyc", "aplican tyc", "aplica t&c", "te damos", "apuesta", "oferta", "pidelo", "llama ya",
  "hazlo ya", "obten hasta", "preaprobado", "pre-aprobado", "pre aprobado", "solicitalo", "aprovecha",
  "participa", "cupo disponible de hasta", "hasta $", "descuento", "promo", "gana hasta",
  "recibe tu plata", "pasate a", "sondeo", "encuesta", "descargala",
];
const NOT_MOVEMENT = [
  "no te alcanzo", "rechazad", "fallid", "no fue posible", "no se pudo", "declinad", "no exitos",
  "suman tus gastos", "sumarian tus gastos", "puntaje", "inscribio", "inscribiste", "se ha asignado",
  "asignado llave", "exonerada", "solicitud de credito", "clave virtual", "ha ingresado", "cambio de clave",
  "pendiente de pago", "solicito el pago", "apertura de cuenta", "nuevo dispositivo", "bienvenido",
  "actualiza tus datos", "recuerda pagar", "proximo pago",
];

// ---------- Tipo ----------

const INCOME = [
  "recibiste", "te envio", "te enviaron", "te llego", "te llegaron", "te transfirio", "te transfirieron",
  "te consigno", "te consignaron", "abono", "abonaron", "consignacion a tu", "consignaron", "transferencia recibida",
  "recibio una transferencia", "recibiste una transferencia", "deposito", "ingreso a tu", "reembolso", "devolucion",
  "pago de nomina", "nomina", "te pagaron", "te pago", "cashback", "te llego plata", "te llego dinero",
  "recibiste plata", "llego plata a tu",
];
const EXPENSE = [
  "pagaste", "compraste", "compra", "transferiste", "enviaste", "pasaste", "retiraste", "retiro", "pago de",
  "pago por", "pago a", "pago en", "debito", "debitamos", "se debito", "cargo", "avance", "realizaste",
  "transferencia", "transfer", "recargaste", "envio de dinero", "giro", "envio exitoso", "tu plata llego",
  "pago exitoso", "compra exitosa", "retiro exitoso", "envio de plata", "el envio", "envio por",
  "realizar un pago", "acabas de realizar", "tu pago por", "pago pse", "pagaste con",
];
const STRONG = [
  "pagaste", "compraste", "transferiste", "enviaste", "retiraste", "recibiste", "te envio", "te enviaron",
  "te llego", "envio exitoso", "envio de plata", "tu plata llego", "acabas de realizar", "realizaste",
  "pago exitoso", "compra exitosa", "transferencia recibida", "abono",
];

// ---------- Montos ----------

const MONEY_SIGN = /(?:\$|cop|COP)\s?(\d[\d.,]*\d|\d)/g;
const MONEY_PLAIN = /(?<![\d*#@/:])(\d{1,3}(?:[.,]\d{3})+(?:[.,]\d{1,2})?|\d+[.,]\d{2})(?![\d/:])/g;

/** "2,000,000.00" | "69.002,48" | "$20.000" | "15000" -> pesos redondeados. */
export function parseAmount(raw: string): number | null {
  const s = raw.trim().replace(/^[.,]+|[.,]+$/g, "");
  if (!s) return null;
  const lastDot = s.lastIndexOf(".");
  const lastComma = s.lastIndexOf(",");
  let normalized: string;
  if (lastDot >= 0 && lastComma >= 0) {
    const dec = lastDot > lastComma ? "." : ",";
    const th = dec === "." ? "," : ".";
    normalized = s.split(th).join("").replace(dec, ".");
  } else if (lastDot >= 0 || lastComma >= 0) {
    const sep = lastDot >= 0 ? "." : ",";
    const count = s.split(sep).length - 1;
    const after = s.length - s.lastIndexOf(sep) - 1;
    normalized = count === 1 && after >= 1 && after <= 2 ? s.replace(sep, ".") : s.split(sep).join("");
  } else normalized = s;
  const v = Number(normalized);
  if (!Number.isFinite(v) || v <= 0 || v > 1e12) return null;
  return Math.round(v);
}

function findFrom(re: RegExp, text: string, from: number): RegExpExecArray | null {
  re.lastIndex = from;
  return re.exec(text);
}

function findAmount(text: string, from: number): number | null {
  const a = findFrom(MONEY_SIGN, text, from);
  if (a) { const v = parseAmount(a[1]); if (v !== null) return v; }
  const b = findFrom(MONEY_PLAIN, text, from);
  if (b) { const v = parseAmount(b[1]); if (v !== null) return v; }
  if (from > 0) return findAmount(text, 0);
  return null;
}

// ---------- Banco ----------

/** Banco por el texto; exige que el nombre esté al principio para no confundir publicidad. */
export function bankFromText(n: string): string | null {
  const head = n.slice(0, 40);
  if (head.includes("bancolombia")) return "BANCOLOMBIA";
  if (head.includes("nequi")) return "NEQUI";
  if (head.includes("daviplata")) return "DAVIPLATA";
  if (head.includes("davivienda")) return "DAVIVIENDA";
  if (head.includes("banco de bogota") || n.includes("bbogota")) return "BOGOTA";
  if (head.startsWith("nu:") || head.startsWith("nu ") || head.includes("nubank") || head.includes("nu colombia")) return "NU";
  if (head.includes("lulo")) return "LULO";
  return null;
}

// ---------- Comercio / persona ----------

const STOP = /\s+(?:el\s+\d|a\s+las\s|con\s|desde\s|por\s|en\s+tu\s|de\s+tu\s|tu\s+cuenta|cuenta\s|fecha|hora\s|ref\b|referencia)|[,;]|\.\s|\.$|\s+\d{1,2}[:/]\d{2}/i;

function cut(s: string): string | null {
  const m = STOP.exec(s);
  const r = (m ? s.slice(0, m.index) : s).trim().replace(/^[.\-:]+|[.\-:]+$/g, "").trim();
  return r.length >= 2 ? r.slice(0, 60) : null;
}

const UPPER_AFTER_A = /\sa\s+([A-ZÁÉÍÓÚÑ][A-ZÁÉÍÓÚÑ0-9*&'.\- ]{2,})/g;
const UPPER_AFTER_DE = /\sde\s+([A-ZÁÉÍÓÚÑ][A-ZÁÉÍÓÚÑ0-9*&'.\- ]{2,})/g;
const AFTER_EN = /\sen\s+(?!tus?\s|sus?\s|el\s|la\s|los\s|las\s|menos\s)(\S.{1,80})/gi;
const NAME_BEFORE_SENT = /([A-ZÁÉÍÓÚÑ][\wÁÉÍÓÚÑáéíóúñ]+(?:\s+[A-ZÁÉÍÓÚÑ][\wÁÉÍÓÚÑáéíóúñ]+){0,4})\s+te\s+envi/g;
const RECEIVED_FROM = /recibida\s+(?:de\s+)?([A-ZÁÉÍÓÚÑ][\w ÁÉÍÓÚÑáéíóúñ.&]{1,40}?)\s*[,.]/g;
const LLAVE = /llave\s+(@?[\w.\-]+)/i;

const all = (re: RegExp, text: string) => [...text.matchAll(re)].map((m) => m[1]);

export function merchant(text: string, type: TxType): string | null {
  const candidates: (string | null)[] = [];
  if (type === "INCOME") {
    candidates.push(...all(NAME_BEFORE_SENT, text).map((x) => x.trim().slice(0, 60)).filter((x) => !/^(Envio|Envío|Hola|Nequi)$/i.test(x)));
    candidates.push(...all(RECEIVED_FROM, text).map(cut));
    candidates.push(...all(UPPER_AFTER_DE, text).map(cut));
  } else {
    candidates.push(...all(AFTER_EN, text).map(cut));
    candidates.push(...all(UPPER_AFTER_A, text).map(cut));
  }
  const bad = /^(CTA|CUENTA|LA LLAVE|TU|SU|BBOGOTA|NEQUI|BANCOLOMBIA)\b/i;
  const ok = candidates.find((c): c is string => !!c && !bad.test(c) && /\p{L}/u.test(c));
  if (ok) return ok;
  const l = LLAVE.exec(text);
  return l ? `Llave ${l[1].replace(/\.+$/, "")}` : null;
}

// ---------- Fecha ----------

const DATE_YMD = /(20\d{2})[/-](\d{1,2})[/-](\d{1,2})(?:\D{1,12}?(\d{1,2}):(\d{2}))?/;
const DATE = /(\d{1,2})\/(\d{1,2})\/(\d{2,4})(?:\D{1,12}?(\d{1,2}):(\d{2}))?/;
const BOGOTA_OFFSET = 5 * 3600 * 1000;

export function dateIn(text: string): number | null {
  const ymd = DATE_YMD.exec(text);
  const m = ymd ?? DATE.exec(text);
  if (!m) return null;
  const d = Number(m[ymd ? 3 : 1]);
  const mo = Number(m[2]);
  let y = Number(m[ymd ? 1 : 3]);
  if (y < 100) y += 2000;
  if (d < 1 || d > 31 || mo < 1 || mo > 12 || y < 2000 || y > 2100) return null;
  const h = m[4] ? Number(m[4]) : 12;
  const mi = m[5] ? Number(m[5]) : 0;
  return Date.UTC(y, mo - 1, d, h, mi) + BOGOTA_OFFSET;
}

// ---------- Principal ----------

export function ownerTokens(name: string): Set<string> {
  return new Set(norm(name).split(/[^a-z]+/).filter((t) => t.length > 2));
}

export function parse(rawText: string, bankHint: string | null, owner: Set<string> = new Set(), allowNoAmount = false): Parsed | null {
  const text = rawText.replace(/\s+/g, " ").trim();
  if (text.length < 8) return null;
  const n = norm(text);
  if (OTP.some((k) => n.includes(k))) return null;
  if (ADS.some((k) => n.includes(k))) return null;
  if (NOT_MOVEMENT.some((k) => n.includes(k))) return null;

  const bank = bankHint ?? bankFromText(n);
  if (!bank) return null;

  const inc = firstIndex(n, INCOME);
  const exp = firstIndex(n, EXPENSE);
  let type: TxType;
  if (inc !== null && (exp === null || inc <= exp || n.includes("recibiste"))) type = "INCOME";
  else if (exp !== null) type = "EXPENSE";
  else return null;
  const verbAt = (type === "INCOME" ? inc : exp) ?? 0;

  let own = false;
  if (n.includes("recargaste") && /desde (tu )?(bancolombia|davivienda|banco|cuenta|pse)/.test(n)) {
    type = "INCOME";
    own = true;
  }

  let amount = findAmount(text, verbAt);
  if (amount === null) {
    if (allowNoAmount && firstIndex(n, STRONG) !== null) amount = 0;
    else return null;
  }

  const m = merchant(text, type);
  if (/de cta .{0,40} a cta /.test(n)) own = true;
  if (m && owner.size >= 2) {
    const mt = new Set(norm(m).split(/[^a-z]+/).filter((t) => t.length > 2));
    let hits = 0;
    mt.forEach((t) => { if (owner.has(t)) hits++; });
    if (hits >= 2) own = true;
  }
  if (own) type = "TRANSFER";
  return { amount, type, bank, merchant: m, occurredAt: dateIn(text) };
}

/** Banco según el remitente del SMS (códigos cortos conocidos) — mismo listado que Sources.kt. */
const SMS_SENDERS: Record<string, string> = {
  "85540": "BANCOLOMBIA", "87400": "BANCOLOMBIA", "85784": "BANCOLOMBIA", "891333": "BANCOLOMBIA", "892445": "BANCOLOMBIA",
  "890806": "NEQUI", "85954": "NEQUI",
  "85264": "BOGOTA",
  "85327": "DAVIVIENDA", "85888": "DAVIVIENDA", "85746": "DAVIVIENDA", "891000": "DAVIVIENDA",
  "85255": "DAVIPLATA", "87718": "DAVIPLATA",
  "898115": "NU",
};
export function bankForSender(sender: string | null | undefined): string | null {
  if (!sender) return null;
  return SMS_SENDERS[sender.replace(/[^\p{L}\p{N}]/gu, "")] ?? bankFromText(norm(sender));
}
