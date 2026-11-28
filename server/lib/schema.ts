import { sql } from "./db";
import { DEFAULT_CATEGORIES } from "./defaults";

const g = globalThis as unknown as { __finSchema?: Promise<void> };

// Fechas de negocio en milisegundos (bigint) para que la sincronización con la app sea trivial.
// `rev` crece en cada escritura: la app pide "todo lo que cambió después de rev X".
const DDL = `
CREATE SEQUENCE IF NOT EXISTS rev_seq;

CREATE TABLE IF NOT EXISTS categories (
  id text PRIMARY KEY,
  name text NOT NULL,
  icon text NOT NULL DEFAULT '?',
  color text NOT NULL DEFAULT '#94A3B8',
  kind text NOT NULL DEFAULT 'EXPENSE',
  budget bigint,
  sort int NOT NULL DEFAULT 0,
  archived boolean NOT NULL DEFAULT false,
  deleted boolean NOT NULL DEFAULT false,
  updated_at bigint NOT NULL DEFAULT 0,
  rev bigint NOT NULL DEFAULT nextval('rev_seq')
);
CREATE INDEX IF NOT EXISTS categories_rev_idx ON categories (rev);

CREATE TABLE IF NOT EXISTS transactions (
  id text PRIMARY KEY,
  amount bigint NOT NULL,
  type text NOT NULL,
  bank text NOT NULL,
  category_id text,
  merchant text,
  note text,
  occurred_at bigint NOT NULL,
  status text NOT NULL,
  source text NOT NULL,
  raw text,
  deleted boolean NOT NULL DEFAULT false,
  updated_at bigint NOT NULL,
  rev bigint NOT NULL DEFAULT nextval('rev_seq')
);
CREATE INDEX IF NOT EXISTS transactions_rev_idx ON transactions (rev);
CREATE INDEX IF NOT EXISTS transactions_occurred_idx ON transactions (occurred_at);

ALTER TABLE transactions ADD COLUMN IF NOT EXISTS concept_id text;

CREATE TABLE IF NOT EXISTS concepts (
  id text PRIMARY KEY,
  category_id text NOT NULL,
  name text NOT NULL,
  sort int NOT NULL DEFAULT 0,
  deleted boolean NOT NULL DEFAULT false,
  updated_at bigint NOT NULL DEFAULT 0,
  rev bigint NOT NULL DEFAULT nextval('rev_seq')
);
CREATE INDEX IF NOT EXISTS concepts_rev_idx ON concepts (rev);

CREATE TABLE IF NOT EXISTS devices (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text,
  token_hash bytea NOT NULL UNIQUE,
  created_at timestamptz NOT NULL DEFAULT now(),
  last_seen timestamptz
);

CREATE TABLE IF NOT EXISTS auth_fails (
  ip text NOT NULL,
  at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS auth_fails_ip_at_idx ON auth_fails (ip, at);

CREATE TABLE IF NOT EXISTS reports (
  month text PRIMARY KEY,
  sent_at timestamptz NOT NULL DEFAULT now()
);
`;

async function create(): Promise<void> {
  await sql.unsafe(DDL);
  for (const [i, c] of DEFAULT_CATEGORIES.entries()) {
    await sql`
      INSERT INTO categories (id, name, icon, color, kind, sort, updated_at)
      VALUES (${c.id}, ${c.name}, ${c.icon}, ${c.color}, ${c.kind}, ${i}, 0)
      ON CONFLICT (id) DO NOTHING`;
  }
}

/** Crea tablas una sola vez por instancia (promesa memoizada; se reintenta si falla). */
export function ensureSchema(): Promise<void> {
  if (!g.__finSchema) {
    g.__finSchema = create().catch((e) => {
      g.__finSchema = undefined;
      throw e;
    });
  }
  return g.__finSchema;
}
