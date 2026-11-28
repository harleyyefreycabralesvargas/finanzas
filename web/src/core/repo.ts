// Operaciones de la app web (todo local). Misma lógica que Repository.kt de Android.
import { db, kvGet, kvGetRaw, kvSet } from "./db";
import { BANKS, DEFAULT_ALERTS, DEFAULT_CATEGORIES, DEFAULT_UI, OWN_TRANSFER, bankName } from "./defaults";
import { ownerTokens, parse } from "./parser";
import { merchantKey, predict, suggest, type Prediction } from "./predictor";
import type { AlertSettings, BackupFile, Category, Concept, Rule, Transaction, TxType, UiSettings } from "./types";

const now = () => Date.now();
const uuid = () => crypto.randomUUID();

export async function init() {
  if ((await db.categories.count()) === 0) await db.categories.bulkPut(DEFAULT_CATEGORIES);
}

// ---------------- Ajustes ----------------

export const getAlerts = () => kvGet<AlertSettings>("alerts", DEFAULT_ALERTS);
export const setAlerts = (a: AlertSettings) => kvSet("alerts", a);
export const getUi = () => kvGet<UiSettings>("ui", DEFAULT_UI);
export const setUi = (u: UiSettings) => kvSet("ui", u);
export const getOwnerName = async () => (await kvGetRaw<string>("ownerName")) ?? "";
export const setOwnerName = (n: string) => kvSet("ownerName", n.trim());

// ---------------- Lecturas ----------------

export const confirmedHistory = () =>
  db.transactions.orderBy("occurredAt").reverse().filter((t) => !t.deleted && t.status === "CONFIRMED").limit(1500).toArray();

export async function predictFor(tx: Transaction): Promise<Prediction[]> {
  return predict(tx, await confirmedHistory());
}

// ---------------- Captura (mensaje pegado) ----------------

export type CaptureResult =
  | { kind: "CREATED"; tx: Transaction }
  | { kind: "DUPLICATE"; tx: Transaction }
  | { kind: "IGNORED" };

/**
 * Lee un mensaje del banco pegado por el usuario (o llegado por el Atajo de iPhone).
 * Devuelve el movimiento creado como PENDIENTE (o confirmado según las reglas) para mostrarlo en el editor.
 */
export async function capture(text: string, at = now()): Promise<CaptureResult> {
  const parsed = parse(text, null, ownerTokens(await getOwnerName()), true);
  if (!parsed) {
    await db.log.add({ at, text: text.slice(0, 1000), result: "IGNORED" });
    return { kind: "IGNORED" };
  }
  const occurredAt = parsed.occurredAt && Math.abs(parsed.occurredAt - at) < 7 * 86_400_000 ? parsed.occurredAt : at;
  const raw = text.slice(0, 2000);
  const dup = await db.transactions.filter((t) => !t.deleted && t.raw === raw).first();
  if (dup) {
    await db.log.add({ at, text: raw, result: "DUPLICATE" });
    return { kind: "DUPLICATE", tx: dup };
  }
  const rules = new Map((await db.rules.toArray()).map((r) => [r.key, r]));
  const sug = suggest(parsed.merchant, parsed.type, rules);
  let tx: Transaction = {
    id: uuid(), amount: parsed.amount, type: parsed.type, bank: parsed.bank,
    categoryId: sug.categoryId, conceptId: sug.conceptId, merchant: parsed.merchant, note: null,
    occurredAt, status: "PENDING", source: "SMS", raw, deleted: false, updatedAt: now(),
  };
  let learned = sug.learned;
  if (tx.amount > 0) {
    const best = (await predictFor(tx))[0];
    if (best && best.score >= 6 && (best.type === "INCOME") === (tx.type === "INCOME")) {
      tx = { ...tx, type: best.type, categoryId: best.categoryId, conceptId: best.conceptId, note: best.note };
      learned = learned || best.score >= 12;
    }
  }
  const a = await getAlerts();
  const belowMin = a.minAmount > 0 && tx.amount > 0 && tx.amount < a.minAmount;
  const auto = tx.amount > 0 && !!tx.categoryId && (
    belowMin ? a.belowMinAction === "AUTO" : a.mode === "AUTO_ALL" || (a.mode === "AUTO_KNOWN" && learned));
  if (auto) tx.status = "CONFIRMED";
  await db.transactions.put(tx);
  await db.log.add({ at, text: raw, result: "OK" });
  return { kind: "CREATED", tx };
}

// ---------------- Movimientos ----------------

export function newManual(type: TxType = "EXPENSE"): Transaction {
  return {
    id: uuid(), amount: 0, type, bank: "EFECTIVO", categoryId: null, conceptId: null, merchant: null, note: null,
    occurredAt: now(), status: "CONFIRMED", source: "MANUAL", raw: null, deleted: false, updatedAt: now(),
  };
}

/** Guarda (crea o edita). Si queda confirmado, aprende comercio → categoría/concepto. */
export async function save(tx: Transaction) {
  await db.transactions.put({ ...tx, updatedAt: now() });
  if (tx.status === "CONFIRMED" && tx.categoryId && tx.type !== "TRANSFER") {
    const k = merchantKey(tx.merchant);
    if (k) await db.rules.put({ key: k, categoryId: tx.categoryId, conceptId: tx.conceptId, updatedAt: now() });
  }
}

export async function confirm(id: string) {
  const t = await db.transactions.get(id);
  if (t) await save({ ...t, status: "CONFIRMED" });
}
export async function skip(id: string) {
  const t = await db.transactions.get(id);
  if (t) await db.transactions.put({ ...t, status: "SKIPPED", updatedAt: now() });
}
export async function remove(id: string) {
  const t = await db.transactions.get(id);
  if (t) await db.transactions.put({ ...t, deleted: true, updatedAt: now() });
}
export async function confirmAllPending(): Promise<number> {
  const list = await db.transactions.filter((t) => !t.deleted && t.status === "PENDING" && t.amount > 0 && !!t.categoryId).toArray();
  for (const t of list) await save({ ...t, status: "CONFIRMED" });
  return list.length;
}

// ---------------- Categorías y conceptos ----------------

export async function saveCategory(c: Category) {
  const exists = await db.categories.get(c.id);
  const sort = exists ? c.sort : ((await db.categories.toArray()).reduce((m, x) => Math.max(m, x.sort), 0) + 1);
  await db.categories.put({ ...c, sort, updatedAt: now() });
}
export async function addCategory(name: string, icon: string, kind: TxType, color: string): Promise<Category> {
  const c: Category = { id: uuid(), name: name.trim(), icon, color, kind, budget: null, sort: 0, archived: false, deleted: false, updatedAt: now() };
  await saveCategory(c);
  return (await db.categories.get(c.id))!;
}
export async function deleteCategory(id: string) {
  if (id === OWN_TRANSFER) return;
  const c = await db.categories.get(id);
  if (c) await db.categories.put({ ...c, deleted: true, updatedAt: now() });
}
export async function saveConcept(categoryId: string, name: string, id?: string): Promise<Concept> {
  const prev = id ? await db.concepts.get(id) : undefined;
  const c: Concept = { ...(prev ?? { id: uuid(), sort: 0, deleted: false }), categoryId, name: name.trim(), updatedAt: now() } as Concept;
  await db.concepts.put(c);
  return c;
}
export async function deleteConcept(id: string) {
  const c = await db.concepts.get(id);
  if (c) await db.concepts.put({ ...c, deleted: true, updatedAt: now() });
}

// ---------------- Empezar de cero ----------------

export async function resetAll(keepLearned: boolean): Promise<number> {
  const t = now();
  const live = await db.transactions.filter((x) => !x.deleted).toArray();
  await db.transactions.bulkPut(live.map((x) => ({ ...x, deleted: true, updatedAt: t })));
  await db.log.clear();
  if (!keepLearned) {
    await db.rules.clear();
    await db.concepts.clear();
    await db.categories.clear();
    await db.categories.bulkPut(DEFAULT_CATEGORIES.map((c) => ({ ...c, updatedAt: t })));
  }
  return live.length;
}

// ---------------- Respaldo (mismo formato que Android: FORMATO-RESPALDO.md) ----------------

export async function exportBackup(): Promise<BackupFile> {
  return {
    app: "mis-finanzas", version: 1, exportedAt: now(),
    categories: await db.categories.toArray(),
    concepts: await db.concepts.toArray(),
    transactions: await db.transactions.toArray(),
    rules: await db.rules.toArray(),
    ownerName: (await getOwnerName()) || null,
    alerts: await getAlerts(),
    ui: await getUi(),
  };
}

/** Une: por cada elemento gana el updatedAt más reciente. */
export async function importBackup(json: string, withSettings: boolean) {
  const f = JSON.parse(json) as BackupFile;
  if (f.app !== "mis-finanzas") throw new Error("Este archivo no es un respaldo de Mis Finanzas");
  let n = { categories: 0, concepts: 0, transactions: 0 };
  await db.transaction("rw", [db.categories, db.concepts, db.transactions, db.rules], async () => {
    for (const c of f.categories ?? []) { const l = await db.categories.get(c.id); if (!l || l.updatedAt < c.updatedAt) { await db.categories.put(c); n.categories++; } }
    for (const c of f.concepts ?? []) { const l = await db.concepts.get(c.id); if (!l || l.updatedAt < c.updatedAt) { await db.concepts.put(c); n.concepts++; } }
    for (const t of f.transactions ?? []) {
      const l = await db.transactions.get(t.id);
      if (!l || l.updatedAt < t.updatedAt) { await db.transactions.put({ ...t, conceptId: t.conceptId ?? null }); n.transactions++; }
    }
    for (const r of f.rules ?? []) { const l = await db.rules.get(r.key); if (!l || l.updatedAt < r.updatedAt) await db.rules.put(r as Rule); }
  });
  if (withSettings) {
    if (f.alerts) await setAlerts({ ...DEFAULT_ALERTS, ...f.alerts });
    if (f.ui) await setUi({ ...DEFAULT_UI, ...f.ui });
    if (f.ownerName) await setOwnerName(f.ownerName);
  }
  return n;
}

/** CSV con ; (Excel en español) de los movimientos confirmados. */
export async function exportCsv(): Promise<string> {
  const cats = new Map((await db.categories.toArray()).map((c) => [c.id, c.name]));
  const cons = new Map((await db.concepts.toArray()).map((c) => [c.id, c.name]));
  const rows = await db.transactions.orderBy("occurredAt").filter((t) => !t.deleted && t.status === "CONFIRMED").toArray();
  const q = (s: string | null | undefined) => `"${(s ?? "").replace(/"/g, '""')}"`;
  const type = (t: TxType) => (t === "INCOME" ? "Ingreso" : t === "TRANSFER" ? "Entre mis cuentas" : "Gasto");
  const lines = rows.map((t) => [
    q(new Date(t.occurredAt).toLocaleString("es-CO", { timeZone: "America/Bogota" })), q(type(t.type)), String(t.amount),
    q(bankName(t.bank)), q(t.categoryId ? cats.get(t.categoryId) : ""), q(t.conceptId ? cons.get(t.conceptId) : ""), q(t.merchant), q(t.note),
  ].join(";"));
  return "﻿Fecha;Tipo;Monto;Banco;Categoría;Concepto;Comercio;Nota\n" + lines.join("\n");
}

/** Descarga un archivo generado en el navegador. */
export function download(name: string, content: string, mime: string) {
  const url = URL.createObjectURL(new Blob([content], { type: mime }));
  const a = document.createElement("a");
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 2000);
}

export const BANK_CODES = BANKS.map((b) => b.code);
