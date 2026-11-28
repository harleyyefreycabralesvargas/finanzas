import type { NextRequest } from "next/server";
import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { handle, invalidInput, json, readJson } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { getCategory, listCategories, upsertCategory } from "@/lib/repo";
import { CatCreate, firstIssue } from "@/lib/adminTx";
import type { Category } from "@/lib/types";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    return json({ categories: await listCategories() });
  });
}

export async function POST(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const parsed = CatCreate.safeParse(await readJson(req));
    if (!parsed.success) throw invalidInput("Categoría inválida: " + firstIssue(parsed.error));
    const d = parsed.data;
    const [{ s }] = await sql<{ s: number }[]>`
      SELECT coalesce(max(sort), -1)::int + 1 AS s FROM categories WHERE kind = ${d.kind}`;
    const c: Category = {
      id: crypto.randomUUID(),
      name: d.name,
      icon: d.icon ?? "📦",
      color: d.color ?? "#94A3B8",
      kind: d.kind,
      budget: d.kind === "EXPENSE" ? (d.budget ?? null) : null,
      sort: d.sort ?? s,
      archived: d.archived ?? false,
      deleted: false,
      updatedAt: Date.now(),
    };
    await upsertCategory(c);
    return json({ category: (await getCategory(c.id)) ?? c }, 201);
  });
}
