import type { NextRequest } from "next/server";
import { ensureSchema } from "@/lib/schema";
import { ApiError, handle, invalidInput, json, readJson } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { getTx, upsertTx } from "@/lib/repo";
import { firstIssue, nextUpdatedAt, TxPatch } from "@/lib/adminTx";
import type { Transaction } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

type Ctx = { params: Promise<{ id: string }> };

async function load(id: string): Promise<Transaction> {
  const t = await getTx(id);
  if (!t || t.deleted) throw new ApiError(404, "NOT_FOUND", "El movimiento no existe");
  return t;
}

export async function PATCH(req: NextRequest, { params }: Ctx) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const { id } = await params;
    const parsed = TxPatch.safeParse(await readJson(req));
    if (!parsed.success) throw invalidInput("Cambios inválidos: " + firstIssue(parsed.error));
    const cur = await load(id);
    const p = parsed.data;
    const next: Transaction = {
      ...cur,
      ...(p.amount !== undefined && { amount: p.amount }),
      ...(p.type !== undefined && { type: p.type }),
      ...(p.bank !== undefined && { bank: p.bank }),
      ...(p.categoryId !== undefined && { categoryId: p.categoryId }),
      // Si cambia la categoría sin indicar concepto, el concepto anterior ya no aplica.
      ...(p.conceptId !== undefined
        ? { conceptId: p.conceptId }
        : p.categoryId !== undefined && p.categoryId !== cur.categoryId && { conceptId: null }),
      ...(p.merchant !== undefined && { merchant: p.merchant }),
      ...(p.note !== undefined && { note: p.note }),
      ...(p.occurredAt !== undefined && { occurredAt: p.occurredAt }),
      ...(p.status !== undefined && { status: p.status }),
      updatedAt: nextUpdatedAt(cur.updatedAt),
    };
    if (!next.categoryId) next.conceptId = null;
    await upsertTx(next);
    return json({ transaction: (await getTx(id)) ?? next });
  });
}

export async function DELETE(req: NextRequest, { params }: Ctx) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const { id } = await params;
    const cur = await load(id);
    await upsertTx({ ...cur, deleted: true, updatedAt: nextUpdatedAt(cur.updatedAt) });
    return json({ ok: true });
  });
}
