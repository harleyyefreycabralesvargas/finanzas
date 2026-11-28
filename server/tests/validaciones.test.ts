import { describe, expect, it, vi } from "vitest";

// repo.ts importa la base de datos: se reemplaza para que ninguna prueba toque la red.
vi.mock("@/lib/db", () => ({ sql: vi.fn() }));

import { CatCreate, CatPatch, ConceptCreate, firstIssue, nextUpdatedAt, TxCreate, TxPatch } from "@/lib/adminTx";
import {
  CategorySchema,
  ConceptSchema,
  toCategory,
  toConcept,
  toTx,
  TxSchema,
  type CategoryRow,
  type ConceptRow,
  type TxRow,
} from "@/lib/repo";

const tx = {
  id: "t1",
  amount: 15000,
  type: "EXPENSE",
  bank: "NEQUI",
  status: "CONFIRMED",
  source: "NOTIFICATION",
  occurredAt: 1_700_000_000_000,
  updatedAt: 1_700_000_000_000,
};

describe("TxSchema (/api/v1/sync)", () => {
  it("acepta un movimiento mínimo y rellena los valores por defecto", () => {
    const r = TxSchema.parse(tx);
    expect(r.categoryId).toBeNull();
    expect(r.conceptId).toBeNull();
    expect(r.merchant).toBeNull();
    expect(r.raw).toBeNull();
    expect(r.deleted).toBe(false);
  });

  it.each([
    ["monto negativo", { amount: -1 }],
    ["monto decimal", { amount: 10.5 }],
    ["monto sobre el tope", { amount: 1e13 + 1 }],
    ["tipo desconocido", { type: "OTRO" }],
    ["estado desconocido", { status: "DONE" }],
    ["origen desconocido", { source: "FAX" }],
    ["id vacío", { id: "" }],
    ["id de más de 64", { id: "x".repeat(65) }],
    ["banco vacío", { bank: "" }],
    ["comercio demasiado largo", { merchant: "m".repeat(121) }],
    ["nota demasiado larga", { note: "n".repeat(501) }],
    ["raw demasiado largo", { raw: "r".repeat(2001) }],
    ["fecha negativa", { occurredAt: -5 }],
  ])("rechaza %s", (_n, cambio) => {
    expect(TxSchema.safeParse({ ...tx, ...cambio }).success).toBe(false);
  });

  it("rechaza si falta un campo obligatorio", () => {
    const { status: _s, ...sinEstado } = tx;
    expect(TxSchema.safeParse(sinEstado).success).toBe(false);
  });
});

describe("CategorySchema y ConceptSchema", () => {
  const cat = { id: "c1", name: "  Comida  ", kind: "EXPENSE", updatedAt: 1 };

  it("recorta el nombre y aplica valores por defecto", () => {
    const r = CategorySchema.parse(cat);
    expect(r.name).toBe("Comida");
    expect(r.icon).toBe("📦");
    expect(r.color).toBe("#94A3B8");
    expect(r.budget).toBeNull();
    expect(r.archived).toBe(false);
  });

  it("rechaza color que no es #RRGGBB, nombre en blanco y presupuesto negativo", () => {
    expect(CategorySchema.safeParse({ ...cat, color: "rojo" }).success).toBe(false);
    expect(CategorySchema.safeParse({ ...cat, color: "#FFF" }).success).toBe(false);
    expect(CategorySchema.safeParse({ ...cat, name: "   " }).success).toBe(false);
    expect(CategorySchema.safeParse({ ...cat, budget: -10 }).success).toBe(false);
  });

  it("ConceptSchema exige categoryId y nombre", () => {
    expect(ConceptSchema.safeParse({ id: "k1", categoryId: "c1", name: "Almuerzo", updatedAt: 1 }).success).toBe(true);
    expect(ConceptSchema.safeParse({ id: "k1", name: "Almuerzo", updatedAt: 1 }).success).toBe(false);
    expect(ConceptSchema.safeParse({ id: "k1", categoryId: "c1", name: "", updatedAt: 1 }).success).toBe(false);
  });
});

describe("validaciones del panel (adminTx)", () => {
  it("TxCreate exige monto, tipo y banco", () => {
    expect(TxCreate.safeParse({ amount: 5, type: "INCOME", bank: "NU" }).success).toBe(true);
    expect(TxCreate.safeParse({ type: "INCOME", bank: "NU" }).success).toBe(false);
    expect(TxCreate.safeParse({ amount: 5, bank: "NU" }).success).toBe(false);
  });

  it("TxPatch acepta objeto vacío y limpia notas en blanco a null", () => {
    expect(TxPatch.parse({})).toEqual({});
    expect(TxPatch.parse({ note: "   " }).note).toBeNull();
    expect(TxPatch.parse({ merchant: "  Éxito " }).merchant).toBe("Éxito");
  });

  it("TxPatch rechaza valores fuera de rango", () => {
    expect(TxPatch.safeParse({ amount: -1 }).success).toBe(false);
    expect(TxPatch.safeParse({ status: "X" }).success).toBe(false);
    expect(TxPatch.safeParse({ note: "n".repeat(501) }).success).toBe(false);
  });

  it("CatCreate / CatPatch / ConceptCreate", () => {
    expect(CatCreate.safeParse({ name: "Casa", kind: "EXPENSE" }).success).toBe(true);
    expect(CatCreate.safeParse({ name: "Casa" }).success).toBe(false);
    expect(CatPatch.safeParse({ color: "#12345G" }).success).toBe(false);
    expect(ConceptCreate.safeParse({ name: "Arriendo", categoryId: "c1" }).success).toBe(true);
    expect(ConceptCreate.safeParse({ name: "Arriendo" }).success).toBe(false);
  });

  it("firstIssue describe el primer problema con su ruta", () => {
    const r = TxCreate.safeParse({ amount: "x", type: "INCOME", bank: "NU" });
    expect(r.success).toBe(false);
    if (!r.success) expect(firstIssue(r.error)).toMatch(/^amount: /);
  });

  it("nextUpdatedAt siempre supera la versión previa", () => {
    const futuro = Date.now() + 10_000_000;
    expect(nextUpdatedAt(futuro)).toBe(futuro + 1);
    expect(nextUpdatedAt(0)).toBeGreaterThan(0);
  });
});

describe("conversión fila -> modelo", () => {
  it("toTx convierte los bigint en texto a número", () => {
    const row: TxRow = {
      id: "t1",
      amount: "15000",
      type: "EXPENSE",
      bank: "NEQUI",
      category_id: null,
      concept_id: null,
      merchant: null,
      note: null,
      occurred_at: "1700000000000",
      status: "CONFIRMED",
      source: "SMS",
      raw: null,
      deleted: false,
      updated_at: "1700000000001",
    };
    const t = toTx(row);
    expect(t.amount).toBe(15000);
    expect(t.occurredAt).toBe(1_700_000_000_000);
    expect(t.updatedAt).toBe(1_700_000_000_001);
    expect(t.categoryId).toBeNull();
  });

  it("toCategory conserva el presupuesto nulo y convierte el presupuesto numérico", () => {
    const base: CategoryRow = {
      id: "c1",
      name: "Casa",
      icon: "🏠",
      color: "#111111",
      kind: "EXPENSE",
      budget: null,
      sort: 1,
      archived: false,
      deleted: false,
      updated_at: "5",
    };
    expect(toCategory(base).budget).toBeNull();
    expect(toCategory({ ...base, budget: "250000" }).budget).toBe(250000);
    expect(toCategory(base).updatedAt).toBe(5);
  });

  it("toConcept mapea category_id a categoryId", () => {
    const row: ConceptRow = { id: "k", category_id: "c1", name: "Luz", sort: 0, deleted: false, updated_at: "9" };
    expect(toConcept(row)).toEqual({ id: "k", categoryId: "c1", name: "Luz", sort: 0, deleted: false, updatedAt: 9 });
  });
});
