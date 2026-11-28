import { z } from "zod";
import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { handle, invalidInput, json, readJson } from "@/lib/http";
import { requireDevice } from "@/lib/device";
import {
  CategorySchema,
  ConceptSchema,
  TxSchema,
  toCategory,
  toConcept,
  toTx,
  upsertCategory,
  upsertConcept,
  upsertTx,
  type CategoryRow,
  type ConceptRow,
  type TxRow,
} from "@/lib/repo";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const PAGE = 1000;

const Body = z.object({
  since: z.number().int().nonnegative().default(0),
  categories: z.array(CategorySchema).max(500).default([]),
  concepts: z.array(ConceptSchema).max(1000).default([]),
  transactions: z.array(TxSchema).max(500).default([]),
});

type WithRev<T> = T & { rev: string };

export async function POST(req: Request) {
  return handle(async () => {
    await ensureSchema();
    await requireDevice(req);
    const parsed = Body.safeParse(await readJson(req, 2_000_000));
    if (!parsed.success) throw invalidInput("Datos de sincronización inválidos: " + parsed.error.issues[0]?.message);
    const { since, categories, concepts, transactions } = parsed.data;

    for (const c of categories) await upsertCategory(c);
    for (const c of concepts) await upsertConcept(c);
    for (const t of transactions) await upsertTx(t);

    const cats = await sql<WithRev<CategoryRow>[]>`SELECT * FROM categories WHERE rev > ${since} ORDER BY rev`;
    const cons = await sql<WithRev<ConceptRow>[]>`SELECT * FROM concepts WHERE rev > ${since} ORDER BY rev`;
    const txs = await sql<WithRev<TxRow>[]>`
      SELECT * FROM transactions WHERE rev > ${since} ORDER BY rev LIMIT ${PAGE + 1}`;
    const more = txs.length > PAGE;
    const page = more ? txs.slice(0, PAGE) : txs;

    // Si hay más páginas, el siguiente "since" es el último rev entregado; categorías y conceptos se reenvían (son pocos).
    const rev = more
      ? Number(page[page.length - 1].rev)
      : Math.max(since, ...[...cats, ...cons, ...page].map((r) => Number(r.rev)));
    return json({
      rev,
      more,
      categories: cats.map(toCategory),
      concepts: cons.map(toConcept),
      transactions: page.map(toTx),
    });
  });
}
