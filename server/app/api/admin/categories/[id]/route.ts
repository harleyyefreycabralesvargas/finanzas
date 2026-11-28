import type { NextRequest } from "next/server";
import { ensureSchema } from "@/lib/schema";
import { ApiError, handle, invalidInput, json, readJson } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { getCategory, upsertCategory } from "@/lib/repo";
import { CatPatch, firstIssue, nextUpdatedAt } from "@/lib/adminTx";
import type { Category } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

type Ctx = { params: Promise<{ id: string }> };

async function load(id: string): Promise<Category> {
  const c = await getCategory(id);
  if (!c || c.deleted) throw new ApiError(404, "NOT_FOUND", "La categoría no existe");
  return c;
}

export async function PATCH(req: NextRequest, { params }: Ctx) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const { id } = await params;
    const parsed = CatPatch.safeParse(await readJson(req));
    if (!parsed.success) throw invalidInput("Cambios inválidos: " + firstIssue(parsed.error));
    const cur = await load(id);
    const p = parsed.data;
    const next: Category = {
      ...cur,
      ...(p.name !== undefined && { name: p.name }),
      ...(p.icon !== undefined && { icon: p.icon }),
      ...(p.color !== undefined && { color: p.color }),
      ...(p.kind !== undefined && { kind: p.kind }),
      ...(p.budget !== undefined && { budget: p.budget }),
      ...(p.sort !== undefined && { sort: p.sort }),
      ...(p.archived !== undefined && { archived: p.archived }),
      updatedAt: nextUpdatedAt(cur.updatedAt),
    };
    if (next.kind !== "EXPENSE") next.budget = null;
    await upsertCategory(next);
    return json({ category: (await getCategory(id)) ?? next });
  });
}

export async function DELETE(req: NextRequest, { params }: Ctx) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const { id } = await params;
    const cur = await load(id);
    await upsertCategory({ ...cur, deleted: true, updatedAt: nextUpdatedAt(cur.updatedAt) });
    return json({ ok: true });
  });
}
