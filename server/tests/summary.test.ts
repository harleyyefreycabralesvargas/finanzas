import { beforeEach, describe, expect, it, vi } from "vitest";

// `sql` falso: cada consulta (plantilla etiquetada) consume el siguiente resultado de la cola.
const cola: unknown[][] = [];
vi.mock("@/lib/db", () => ({
  sql: vi.fn(async () => cola.shift() ?? []),
}));

import { computeSummary, fullHistory, monthTotals } from "@/lib/summary";

beforeEach(() => {
  cola.length = 0;
});

const catRow = (o: Record<string, unknown>) => ({
  id: "c1", name: "Comida", icon: "🍔", color: "#111111", kind: "EXPENSE", budget: null,
  sort: 0, archived: false, deleted: false, updated_at: "1", ...o,
});

describe("computeSummary", () => {
  it("arma totales, categorías con presupuesto sin gasto, bancos, días y 12 meses", async () => {
    // Orden de las consultas en computeSummary:
    // categorías, totales por tipo, pendientes, conceptos, por categoría, por banco, por día, por mes, top 10.
    cola.push(
      [catRow({}), catRow({ id: "c2", name: "Ocio", budget: "100000" })],
      [{ type: "EXPENSE", total: "30000" }, { type: "INCOME", total: "100000" }],
      [{ n: 2 }],
      [{ id: "k1", category_id: "c1", name: "Almuerzo", sort: 0, deleted: false, updated_at: "1" }],
      [
        { category_id: "c1", concept_id: "k1", type: "EXPENSE", total: "20000", n: 2 },
        { category_id: "c1", concept_id: null, type: "EXPENSE", total: "10000", n: 1 },
        { category_id: null, concept_id: null, type: "INCOME", total: "100000", n: 1 },
      ],
      [
        { bank: "NEQUI", type: "EXPENSE", total: "30000" },
        { bank: "NEQUI", type: "INCOME", total: "100000" },
      ],
      [{ d: 3, type: "EXPENSE", total: "30000" }],
      [{ m: "2026-10", type: "EXPENSE", total: "30000" }],
      [],
    );
    const s = await computeSummary("2026-10");

    expect(s.month).toBe("2026-10");
    expect(s.expense).toBe(30000);
    expect(s.income).toBe(100000);
    expect(s.transfer).toBe(0);
    expect(s.pending).toBe(2);

    const comida = s.byCategory.find((c) => c.id === "c1")!;
    expect(comida.total).toBe(30000);
    expect(comida.count).toBe(3);
    expect(comida.concepts.map((c) => [c.name, c.total])).toEqual([["Almuerzo", 20000], ["Sin concepto", 10000]]);

    // Presupuesto sin gasto aparece igual, y los gastos van antes que los ingresos.
    const ocio = s.byCategory.find((c) => c.id === "c2")!;
    expect(ocio).toMatchObject({ total: 0, budget: 100000, count: 0 });
    expect(s.byCategory.map((c) => c.kind)).toEqual(["EXPENSE", "EXPENSE", "INCOME"]);
    expect(s.byCategory.at(-1)!.name).toBe("Sin categoría");

    expect(s.byBank).toEqual([{ bank: "NEQUI", expense: 30000, income: 100000 }]);

    expect(s.daily).toHaveLength(31);
    expect(s.daily[2]).toEqual({ day: 3, expense: 30000, income: 0 });

    expect(s.months).toHaveLength(12);
    expect(s.months[0].month).toBe("2025-11");
    expect(s.months[11]).toEqual({ month: "2026-10", income: 0, expense: 30000 });
    expect(s.top).toEqual([]);
  });

  it("un mes vacío devuelve ceros y sin categorías", async () => {
    cola.push([], [], [{ n: 0 }], [], [], [], [], [], []);
    const s = await computeSummary("2026-02");
    expect(s).toMatchObject({ income: 0, expense: 0, transfer: 0, pending: 0, byCategory: [], byBank: [], top: [] });
    expect(s.daily).toHaveLength(28);
  });

  it("no cuenta un concepto que pertenece a otra categoría", async () => {
    cola.push(
      [catRow({})],
      [{ type: "EXPENSE", total: "5" }],
      [{ n: 0 }],
      [{ id: "k9", category_id: "otra", name: "Ajeno", sort: 0, deleted: false, updated_at: "1" }],
      [{ category_id: "c1", concept_id: "k9", type: "EXPENSE", total: "5", n: 1 }],
      [], [], [], [],
    );
    const s = await computeSummary("2026-10");
    expect(s.byCategory[0].concepts).toEqual([]); // todo "Sin concepto" => sin desglose
  });
});

describe("monthTotals / fullHistory", () => {
  it("monthTotals agrupa por mes y tipo, ordenado", async () => {
    cola.push([
      { m: "2026-09", type: "INCOME", total: "10" },
      { m: "2026-08", type: "EXPENSE", total: "4" },
      { m: "2026-09", type: "EXPENSE", total: "6" },
    ]);
    expect(await monthTotals(0, 1)).toEqual([
      { month: "2026-08", income: 0, expense: 4 },
      { month: "2026-09", income: 10, expense: 6 },
    ]);
  });

  it("fullHistory rellena los meses sin movimientos y devuelve [] si no hay datos", async () => {
    cola.push([
      { m: "2026-08", type: "EXPENSE", total: "4" },
      { m: "2026-10", type: "INCOME", total: "7" },
    ]);
    expect(await fullHistory("2026-11")).toEqual([
      { month: "2026-08", income: 0, expense: 4 },
      { month: "2026-09", income: 0, expense: 0 },
      { month: "2026-10", income: 7, expense: 0 },
      { month: "2026-11", income: 0, expense: 0 },
    ]);
    cola.push([]);
    expect(await fullHistory("2026-11")).toEqual([]);
  });
});
