import { z } from "zod";
import { sql } from "./db";
import type { Category, Concept, Transaction } from "./types";

export interface ConceptRow {
  id: string;
  category_id: string;
  name: string;
  sort: number;
  deleted: boolean;
  updated_at: string;
}

export const toConcept = (r: ConceptRow): Concept => ({
  id: r.id,
  categoryId: r.category_id,
  name: r.name,
  sort: r.sort,
  deleted: r.deleted,
  updatedAt: Number(r.updated_at),
});

export interface CategoryRow {
  id: string;
  name: string;
  icon: string;
  color: string;
  kind: Category["kind"];
  budget: string | null;
  sort: number;
  archived: boolean;
  deleted: boolean;
  updated_at: string;
}

export interface TxRow {
  id: string;
  amount: string;
  type: Transaction["type"];
  bank: string;
  category_id: string | null;
  concept_id: string | null;
  merchant: string | null;
  note: string | null;
  occurred_at: string;
  status: Transaction["status"];
  source: Transaction["source"];
  raw: string | null;
  deleted: boolean;
  updated_at: string;
}

export const toCategory = (r: CategoryRow): Category => ({
  id: r.id,
  name: r.name,
  icon: r.icon,
  color: r.color,
  kind: r.kind,
  budget: r.budget === null ? null : Number(r.budget),
  sort: r.sort,
  archived: r.archived,
  deleted: r.deleted,
  updatedAt: Number(r.updated_at),
});

export const toTx = (r: TxRow): Transaction => ({
  id: r.id,
  amount: Number(r.amount),
  type: r.type,
  bank: r.bank,
  categoryId: r.category_id,
  conceptId: r.concept_id,
  merchant: r.merchant,
  note: r.note,
  occurredAt: Number(r.occurred_at),
  status: r.status,
  source: r.source,
  raw: r.raw,
  deleted: r.deleted,
  updatedAt: Number(r.updated_at),
});

// ---------------- Validación (compartida por /api/v1/sync y el panel) ----------------

const id = z.string().min(1).max(64);
const kind = z.enum(["EXPENSE", "INCOME", "TRANSFER"]);
const ms = z.number().int().nonnegative();

export const CategorySchema = z.object({
  id,
  name: z.string().trim().min(1).max(60),
  icon: z.string().max(16).default("📦"),
  color: z.string().regex(/^#[0-9a-fA-F]{6}$/).default("#94A3B8"),
  kind,
  budget: z.number().int().nonnegative().nullable().default(null),
  sort: z.number().int().default(0),
  archived: z.boolean().default(false),
  deleted: z.boolean().default(false),
  updatedAt: ms,
});

export const TxSchema = z.object({
  id,
  amount: z.number().int().nonnegative().max(1e13),
  type: kind,
  bank: z.string().min(1).max(32),
  categoryId: id.nullable().default(null),
  conceptId: id.nullable().default(null),
  merchant: z.string().max(120).nullable().default(null),
  note: z.string().max(500).nullable().default(null),
  occurredAt: ms,
  status: z.enum(["PENDING", "CONFIRMED", "SKIPPED"]),
  source: z.enum(["NOTIFICATION", "SMS", "MANUAL", "WEB"]),
  raw: z.string().max(2000).nullable().default(null),
  deleted: z.boolean().default(false),
  updatedAt: ms,
});

// ---------------- Escritura (gana el updatedAt más reciente; empate: gana la entrante) ----------------

export async function upsertCategory(c: Category): Promise<void> {
  await sql`
    INSERT INTO categories (id, name, icon, color, kind, budget, sort, archived, deleted, updated_at)
    VALUES (${c.id}, ${c.name}, ${c.icon}, ${c.color}, ${c.kind}, ${c.budget}, ${c.sort}, ${c.archived}, ${c.deleted}, ${c.updatedAt})
    ON CONFLICT (id) DO UPDATE SET
      name = excluded.name, icon = excluded.icon, color = excluded.color, kind = excluded.kind,
      budget = excluded.budget, sort = excluded.sort, archived = excluded.archived, deleted = excluded.deleted,
      updated_at = excluded.updated_at, rev = nextval('rev_seq')
    WHERE categories.updated_at <= excluded.updated_at`;
}

export const ConceptSchema = z.object({
  id,
  categoryId: id,
  name: z.string().trim().min(1).max(60),
  sort: z.number().int().default(0),
  deleted: z.boolean().default(false),
  updatedAt: ms,
});

export async function upsertConcept(c: Concept): Promise<void> {
  await sql`
    INSERT INTO concepts (id, category_id, name, sort, deleted, updated_at)
    VALUES (${c.id}, ${c.categoryId}, ${c.name}, ${c.sort}, ${c.deleted}, ${c.updatedAt})
    ON CONFLICT (id) DO UPDATE SET
      category_id = excluded.category_id, name = excluded.name, sort = excluded.sort, deleted = excluded.deleted,
      updated_at = excluded.updated_at, rev = nextval('rev_seq')
    WHERE concepts.updated_at <= excluded.updated_at`;
}

export async function listConcepts(): Promise<Concept[]> {
  const rows = await sql<ConceptRow[]>`SELECT * FROM concepts WHERE NOT deleted ORDER BY category_id, sort, name`;
  return rows.map(toConcept);
}

export async function upsertTx(t: Transaction): Promise<void> {
  await sql`
    INSERT INTO transactions (id, amount, type, bank, category_id, concept_id, merchant, note, occurred_at, status, source, raw, deleted, updated_at)
    VALUES (${t.id}, ${t.amount}, ${t.type}, ${t.bank}, ${t.categoryId}, ${t.conceptId}, ${t.merchant}, ${t.note}, ${t.occurredAt},
            ${t.status}, ${t.source}, ${t.raw}, ${t.deleted}, ${t.updatedAt})
    ON CONFLICT (id) DO UPDATE SET
      amount = excluded.amount, type = excluded.type, bank = excluded.bank, category_id = excluded.category_id,
      concept_id = excluded.concept_id, merchant = excluded.merchant, note = excluded.note, occurred_at = excluded.occurred_at, status = excluded.status,
      source = excluded.source, raw = excluded.raw, deleted = excluded.deleted, updated_at = excluded.updated_at,
      rev = nextval('rev_seq')
    WHERE transactions.updated_at <= excluded.updated_at`;
}

export async function listCategories(): Promise<Category[]> {
  const rows = await sql<CategoryRow[]>`SELECT * FROM categories WHERE NOT deleted ORDER BY kind, sort, name`;
  return rows.map(toCategory);
}

export async function getTx(txId: string): Promise<Transaction | null> {
  const [r] = await sql<TxRow[]>`SELECT * FROM transactions WHERE id = ${txId}`;
  return r ? toTx(r) : null;
}

export async function getCategory(catId: string): Promise<Category | null> {
  const [r] = await sql<CategoryRow[]>`SELECT * FROM categories WHERE id = ${catId}`;
  return r ? toCategory(r) : null;
}

export async function getConcept(conceptId: string): Promise<Concept | null> {
  const [r] = await sql<ConceptRow[]>`SELECT * FROM concepts WHERE id = ${conceptId}`;
  return r ? toConcept(r) : null;
}
