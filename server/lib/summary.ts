import { sql } from "./db";
import { monthRange, shiftMonth, TZ_OFFSET_MS } from "./money";
import { toCategory, toConcept, toTx, type CategoryRow, type ConceptRow, type TxRow } from "./repo";
import type { Category, CategoryTotal, Concept, MonthSummary, Transaction, TxType } from "./types";

const DAY_MS = 86_400_000;

export const UNCATEGORIZED = { name: "Sin categoría", icon: "❔", color: "#64748B" };

async function allCategories(): Promise<Map<string, Category>> {
  // Incluye borradas: así un movimiento viejo conserva el nombre de su categoría.
  const rows = await sql<CategoryRow[]>`SELECT * FROM categories`;
  return new Map(rows.map((r) => [r.id, toCategory(r)]));
}

async function allConcepts(): Promise<Map<string, Concept>> {
  const rows = await sql<ConceptRow[]>`SELECT * FROM concepts`;
  return new Map(rows.map((r) => [r.id, toConcept(r)]));
}

/** Resumen de un mes (solo CONFIRMED y no borrados). */
export async function computeSummary(month: string): Promise<MonthSummary> {
  const [start, end] = monthRange(month);
  const cats = await allCategories();

  const totals = await sql<{ type: TxType; total: string }[]>`
    SELECT type, coalesce(sum(amount), 0)::text AS total FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND occurred_at >= ${start} AND occurred_at < ${end}
    GROUP BY type`;
  const tot = (t: TxType) => Number(totals.find((r) => r.type === t)?.total ?? 0);

  const [{ n: pending }] = await sql<{ n: number }[]>`
    SELECT count(*)::int AS n FROM transactions WHERE status = 'PENDING' AND NOT deleted`;

  // ---- Por categoría (con desglose por concepto) ----
  const concepts = await allConcepts();
  const byCatRows = await sql<{ category_id: string | null; concept_id: string | null; type: TxType; total: string; n: number }[]>`
    SELECT category_id, concept_id, type, sum(amount)::text AS total, count(*)::int AS n FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND type IN ('EXPENSE', 'INCOME')
      AND occurred_at >= ${start} AND occurred_at < ${end}
    GROUP BY category_id, concept_id, type`;
  const catMap = new Map<string, CategoryTotal>();
  const keyOf = (id: string | null, kind: TxType) => `${kind}:${id ?? ""}`;
  for (const r of byCatRows) {
    const c = r.category_id ? cats.get(r.category_id) : undefined;
    const id = c ? c.id : null;
    const k = keyOf(id, r.type);
    let ct = catMap.get(k);
    if (!ct) {
      ct = {
        id,
        name: c?.name ?? UNCATEGORIZED.name,
        icon: c?.icon ?? UNCATEGORIZED.icon,
        color: c?.color ?? UNCATEGORIZED.color,
        kind: r.type,
        total: 0,
        budget: r.type === "EXPENSE" ? (c?.budget ?? null) : null,
        count: 0,
        concepts: [],
      };
      catMap.set(k, ct);
    }
    const total = Number(r.total);
    ct.total += total;
    ct.count += r.n;
    // El concepto solo cuenta si pertenece a la categoría del movimiento.
    const co = r.concept_id ? concepts.get(r.concept_id) : undefined;
    const coId = co && id && co.categoryId === id ? co.id : null;
    const cc = ct.concepts.find((x) => x.id === coId);
    if (cc) {
      cc.total += total;
      cc.count += r.n;
    } else {
      ct.concepts.push({ id: coId, name: co && coId ? co.name : "Sin concepto", total, count: r.n });
    }
  }
  for (const ct of catMap.values()) {
    // Si nada tiene concepto, no hace falta desglose.
    if (ct.concepts.every((x) => x.id === null)) ct.concepts = [];
    ct.concepts.sort((a, b) => (a.id === null ? 1 : b.id === null ? -1 : b.total - a.total));
  }
  // Categorías de gasto con presupuesto aunque no tengan gastos este mes.
  for (const c of cats.values()) {
    if (c.deleted || c.archived || c.kind !== "EXPENSE" || c.budget === null) continue;
    const k = keyOf(c.id, "EXPENSE");
    if (!catMap.has(k)) {
      catMap.set(k, { id: c.id, name: c.name, icon: c.icon, color: c.color, kind: "EXPENSE", total: 0, budget: c.budget, count: 0, concepts: [] });
    }
  }
  const byCategory = [...catMap.values()].sort((a, b) =>
    a.kind !== b.kind ? (a.kind === "EXPENSE" ? -1 : 1) : b.total - a.total || (b.budget ?? 0) - (a.budget ?? 0),
  );

  // ---- Por banco ----
  const bankRows = await sql<{ bank: string; type: TxType; total: string }[]>`
    SELECT bank, type, sum(amount)::text AS total FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND type IN ('EXPENSE', 'INCOME')
      AND occurred_at >= ${start} AND occurred_at < ${end}
    GROUP BY bank, type`;
  const bankMap = new Map<string, { bank: string; expense: number; income: number }>();
  for (const r of bankRows) {
    const b = bankMap.get(r.bank) ?? { bank: r.bank, expense: 0, income: 0 };
    if (r.type === "EXPENSE") b.expense += Number(r.total);
    else b.income += Number(r.total);
    bankMap.set(r.bank, b);
  }
  const byBank = [...bankMap.values()].sort((a, b) => b.expense - a.expense || b.income - a.income);

  // ---- Diario (start es medianoche de Colombia y no hay horario de verano) ----
  const dayRows = await sql<{ d: number; type: TxType; total: string }[]>`
    SELECT floor((occurred_at - ${start}) / ${DAY_MS})::int + 1 AS d, type, sum(amount)::text AS total
    FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND type IN ('EXPENSE', 'INCOME')
      AND occurred_at >= ${start} AND occurred_at < ${end}
    GROUP BY 1, type`;
  const daysInMonth = Math.round((end - start) / DAY_MS);
  const daily = Array.from({ length: daysInMonth }, (_, i) => ({ day: i + 1, expense: 0, income: 0 }));
  for (const r of dayRows) {
    const d = daily[r.d - 1];
    if (!d) continue;
    if (r.type === "EXPENSE") d.expense += Number(r.total);
    else d.income += Number(r.total);
  }

  // ---- Últimos 12 meses ----
  const first = shiftMonth(month, -11);
  const months = await monthTotals(monthRange(first)[0], end);
  const monthsFilled: MonthSummary["months"] = [];
  for (let i = 0; i < 12; i++) {
    const m = shiftMonth(first, i);
    const f = months.find((x) => x.month === m);
    monthsFilled.push({ month: m, income: f?.income ?? 0, expense: f?.expense ?? 0 });
  }

  // ---- Top 10 gastos ----
  const topRows = await sql<TxRow[]>`
    SELECT * FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND type = 'EXPENSE'
      AND occurred_at >= ${start} AND occurred_at < ${end}
    ORDER BY amount DESC, occurred_at DESC LIMIT 10`;

  return {
    month,
    income: tot("INCOME"),
    expense: tot("EXPENSE"),
    transfer: tot("TRANSFER"),
    pending,
    byCategory,
    byBank,
    daily,
    months: monthsFilled,
    top: topRows.map(toTx),
  };
}

export interface MonthTotal {
  month: string;
  income: number;
  expense: number;
}

/** Totales por mes en [from, to) (ms). Solo meses con movimientos. */
export async function monthTotals(from: number, to: number): Promise<MonthTotal[]> {
  const rows = await sql<{ m: string; type: TxType; total: string }[]>`
    SELECT to_char(to_timestamp((occurred_at - ${TZ_OFFSET_MS}) / 1000.0) AT TIME ZONE 'UTC', 'YYYY-MM') AS m, type, sum(amount)::text AS total FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND type IN ('EXPENSE', 'INCOME')
      AND occurred_at >= ${from} AND occurred_at < ${to}
    GROUP BY 1, type ORDER BY 1`;
  const map = new Map<string, MonthTotal>();
  for (const r of rows) {
    const t = map.get(r.m) ?? { month: r.m, income: 0, expense: 0 };
    if (r.type === "EXPENSE") t.expense += Number(r.total);
    else t.income += Number(r.total);
    map.set(r.m, t);
  }
  return [...map.values()].sort((a, b) => a.month.localeCompare(b.month));
}

/** Histórico: todos los meses desde el primer movimiento hasta `untilMonth` (incluido), sin huecos. */
export async function fullHistory(untilMonth: string): Promise<MonthTotal[]> {
  const end = monthRange(untilMonth)[1];
  const totals = await monthTotals(0, end);
  if (totals.length === 0) return [];
  const out: MonthTotal[] = [];
  for (let m = totals[0].month; m <= untilMonth; m = shiftMonth(m, 1)) {
    const f = totals.find((x) => x.month === m);
    out.push({ month: m, income: f?.income ?? 0, expense: f?.expense ?? 0 });
  }
  return out;
}

/** Movimientos confirmados (para CSV). Sin `month` = todo el histórico. Orden cronológico. */
export async function confirmedTransactions(month?: string): Promise<Transaction[]> {
  const [start, end] = month ? monthRange(month) : [0, Number.MAX_SAFE_INTEGER];
  const rows = await sql<TxRow[]>`
    SELECT * FROM transactions
    WHERE status = 'CONFIRMED' AND NOT deleted AND occurred_at >= ${start} AND occurred_at < ${end}
    ORDER BY occurred_at, id`;
  return rows.map(toTx);
}

export { allCategories, allConcepts };
