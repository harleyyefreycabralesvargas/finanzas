import type { NextRequest } from "next/server";
import { ensureSchema } from "@/lib/schema";
import { ApiError, handle, invalidInput, json, readJson } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { getConcept, upsertConcept } from "@/lib/repo";
import { ConceptPatch, firstIssue, nextUpdatedAt } from "@/lib/adminTx";
import type { Concept } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

type Ctx = { params: Promise<{ id: string }> };

async function load(id: string): Promise<Concept> {
  const c = await getConcept(id);
  if (!c || c.deleted) throw new ApiError(404, "NOT_FOUND", "El concepto no existe");
  return c;
}

export async function PATCH(req: NextRequest, { params }: Ctx) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const { id } = await params;
    const parsed = ConceptPatch.safeParse(await readJson(req));
    if (!parsed.success) throw invalidInput("Cambios inválidos: " + firstIssue(parsed.error));
    const cur = await load(id);
    const p = parsed.data;
    const next: Concept = {
      ...cur,
      ...(p.name !== undefined && { name: p.name }),
      ...(p.categoryId !== undefined && { categoryId: p.categoryId }),
      ...(p.sort !== undefined && { sort: p.sort }),
      updatedAt: nextUpdatedAt(cur.updatedAt),
    };
    await upsertConcept(next);
    return json({ concept: (await getConcept(id)) ?? next });
  });
}

export async function DELETE(req: NextRequest, { params }: Ctx) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const { id } = await params;
    const cur = await load(id);
    await upsertConcept({ ...cur, deleted: true, updatedAt: nextUpdatedAt(cur.updatedAt) });
    return json({ ok: true });
  });
}
