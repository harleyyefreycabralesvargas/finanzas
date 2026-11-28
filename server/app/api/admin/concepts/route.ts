import type { NextRequest } from "next/server";
import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { ApiError, handle, invalidInput, json, readJson } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { getCategory, getConcept, listConcepts, upsertConcept } from "@/lib/repo";
import { ConceptCreate, firstIssue } from "@/lib/adminTx";
import type { Concept } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    return json({ concepts: await listConcepts() });
  });
}

export async function POST(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const parsed = ConceptCreate.safeParse(await readJson(req));
    if (!parsed.success) throw invalidInput("Concepto inválido: " + firstIssue(parsed.error));
    const d = parsed.data;
    const cat = await getCategory(d.categoryId);
    if (!cat || cat.deleted) throw new ApiError(404, "NOT_FOUND", "La categoría no existe");
    const [{ s }] = await sql<{ s: number }[]>`
      SELECT coalesce(max(sort), -1)::int + 1 AS s FROM concepts WHERE category_id = ${d.categoryId}`;
    const c: Concept = {
      id: crypto.randomUUID(),
      categoryId: d.categoryId,
      name: d.name,
      sort: d.sort ?? s,
      deleted: false,
      updatedAt: Date.now(),
    };
    await upsertConcept(c);
    return json({ concept: (await getConcept(c.id)) ?? c }, 201);
  });
}
