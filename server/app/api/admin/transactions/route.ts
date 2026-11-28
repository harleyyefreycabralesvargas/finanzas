import type { NextRequest } from "next/server";
import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { handle, invalidInput, json, readJson } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { monthRange, MONTH_RE } from "@/lib/money";
import { getTx, toTx, upsertTx, type TxRow } from "@/lib/repo";
import { firstIssue, TxCreate } from "@/lib/adminTx";
import type { Transaction } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const TYPES = ["EXPENSE", "INCOME", "TRANSFER"];
const STATUSES = ["PENDING", "CONFIRMED", "SKIPPED"];

export async function GET(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const p = req.nextUrl.searchParams;
    const month = p.get("month") || "";
    const status = p.get("status") || "";
    const bank = p.get("bank") || "";
    const categoryId = p.get("categoryId") || "";
    const type = p.get("type") || "";
    const conceptId = p.get("conceptId") || "";
    const q = (p.get("q") || "").trim().slice(0, 100);

    if (month && !MONTH_RE.test(month)) throw invalidInput("Mes inválido (usa AAAA-MM)");
    if (status && !STATUSES.includes(status)) throw invalidInput("Estado inválido");
    if (type && !TYPES.includes(type)) throw invalidInput("Tipo inválido");
    const [start, end] = month ? monthRange(month) : [0, Number.MAX_SAFE_INTEGER];
    const like = `%${q.replace(/[\\%_]/g, (c) => "\\" + c)}%`;

    const rows = await sql<TxRow[]>`
      SELECT * FROM transactions
      WHERE NOT deleted AND occurred_at >= ${start} AND occurred_at < ${end}
        ${status ? sql`AND status = ${status}` : sql``}
        ${bank ? sql`AND bank = ${bank}` : sql``}
        ${type ? sql`AND type = ${type}` : sql``}
        ${categoryId === "none" ? sql`AND category_id IS NULL` : categoryId ? sql`AND category_id = ${categoryId}` : sql``}
        ${conceptId ? sql`AND concept_id = ${conceptId}` : sql``}
        ${q ? sql`AND (merchant ILIKE ${like} OR note ILIKE ${like} OR raw ILIKE ${like})` : sql``}
      ORDER BY occurred_at DESC, id LIMIT 2000`;
    return json({ transactions: rows.map(toTx) });
  });
}

export async function POST(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const parsed = TxCreate.safeParse(await readJson(req));
    if (!parsed.success) throw invalidInput("Movimiento inválido: " + firstIssue(parsed.error));
    const d = parsed.data;
    const now = Date.now();
    const tx: Transaction = {
      id: crypto.randomUUID(),
      amount: d.amount,
      type: d.type,
      bank: d.bank,
      categoryId: d.categoryId ?? null,
      conceptId: d.categoryId ? (d.conceptId ?? null) : null,
      merchant: d.merchant ?? null,
      note: d.note ?? null,
      occurredAt: d.occurredAt ?? now,
      status: d.status ?? "CONFIRMED",
      source: "WEB",
      raw: null,
      deleted: false,
      updatedAt: now,
    };
    await upsertTx(tx);
    return json({ transaction: (await getTx(tx.id)) ?? tx }, 201);
  });
}
