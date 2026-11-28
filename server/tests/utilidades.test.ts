import { describe, expect, it, vi } from "vitest";
import { buildCsv } from "@/lib/csv";
import { ApiError, clientIp, handle, readJson } from "@/lib/http";
import {
  currentMonth,
  fromLocalInput,
  localDateTime,
  MONTH_RE,
  monthRange,
  shiftMonth,
  toLocalInput,
} from "@/lib/money";
import { newDeviceToken, safeEqualStr, sha256 } from "@/lib/crypto";
import type { Category, Concept, Transaction } from "@/lib/types";

describe("fechas y meses (hora de Colombia, UTC-5)", () => {
  it("MONTH_RE acepta AAAA-MM válidos y rechaza el resto", () => {
    for (const ok of ["2026-01", "2026-12", "1999-09"]) expect(MONTH_RE.test(ok)).toBe(true);
    for (const mal of ["2026-00", "2026-13", "26-01", "2026-1", "2026-01-01", ""]) expect(MONTH_RE.test(mal)).toBe(false);
  });

  it("monthRange arranca a medianoche de Colombia", () => {
    const [ini, fin] = monthRange("2026-10");
    expect(ini).toBe(Date.UTC(2026, 9, 1, 5));
    expect(fin).toBe(Date.UTC(2026, 10, 1, 5));
  });

  it("shiftMonth cruza años en ambos sentidos", () => {
    expect(shiftMonth("2026-01", -1)).toBe("2025-12");
    expect(shiftMonth("2026-12", 1)).toBe("2027-01");
    expect(shiftMonth("2026-03", -11)).toBe("2025-04");
  });

  it("currentMonth usa la hora local: la madrugada UTC del día 1 aún es el mes anterior", () => {
    expect(currentMonth(Date.UTC(2026, 10, 1, 3, 0))).toBe("2026-10");
    expect(currentMonth(Date.UTC(2026, 10, 1, 6, 0))).toBe("2026-11");
  });

  it("localDateTime y los helpers de input datetime-local son inversos", () => {
    const ms = Date.UTC(2026, 9, 3, 19, 22); // 14:22 en Colombia
    expect(localDateTime(ms)).toBe("2026-10-03 14:22");
    expect(toLocalInput(ms)).toBe("2026-10-03T14:22");
    expect(fromLocalInput("2026-10-03T14:22")).toBe(ms);
  });
});

describe("buildCsv", () => {
  const cat: Category = {
    id: "c1", name: "Comida", icon: "🍔", color: "#fff000", kind: "EXPENSE", budget: null,
    sort: 0, archived: false, deleted: false, updatedAt: 1,
  };
  const con: Concept = { id: "k1", categoryId: "c1", name: "Almuerzo", sort: 0, deleted: false, updatedAt: 1 };
  const base: Transaction = {
    id: "t1", amount: 12000, type: "EXPENSE", bank: "NEQUI", categoryId: "c1", conceptId: "k1",
    merchant: 'Rest "El Sol"; centro', note: null, occurredAt: Date.UTC(2026, 9, 3, 19, 22),
    status: "CONFIRMED", source: "SMS", raw: null, deleted: false, updatedAt: 1,
  };

  it("empieza con BOM, usa ';' y CRLF, y escapa comillas y separadores", () => {
    const csv = buildCsv([base], new Map([["c1", cat]]), new Map([["k1", con]]));
    expect(csv.startsWith("﻿")).toBe(true);
    const lineas = csv.split("\r\n");
    expect(lineas[0]).toBe("﻿Fecha;Tipo;Monto;Banco;Categoría;Concepto;Comercio;Nota;Origen");
    expect(lineas[1]).toBe('2026-10-03 14:22;Gasto;12000;Nequi;Comida;Almuerzo;"Rest ""El Sol""; centro";;SMS');
    expect(lineas[2]).toBe(""); // termina con salto de línea
  });

  it("usa 'Sin categoría' y deja vacíos concepto y nota", () => {
    const t = { ...base, categoryId: null, conceptId: null, merchant: null, source: "WEB" as const };
    const fila = buildCsv([t], new Map(), new Map()).split("\r\n")[1];
    expect(fila).toBe("2026-10-03 14:22;Gasto;12000;Nequi;Sin categoría;;;;Panel web");
  });
});

describe("http", () => {
  it("clientIp toma el primer valor de x-forwarded-for, luego x-real-ip y por último 'unknown'", () => {
    const r = (h: Record<string, string>) => new Request("http://x/", { headers: h });
    expect(clientIp(r({ "x-forwarded-for": "1.2.3.4, 5.6.7.8" }))).toBe("1.2.3.4");
    expect(clientIp(r({ "x-real-ip": "9.9.9.9" }))).toBe("9.9.9.9");
    expect(clientIp(r({}))).toBe("unknown");
  });

  const post = (body: string, headers: Record<string, string> = {}) =>
    new Request("http://x/", { method: "POST", body, headers });

  it("readJson devuelve el JSON y rechaza JSON roto con 400", async () => {
    expect(await readJson(post('{"a":1}'))).toEqual({ a: 1 });
    await expect(readJson(post("{roto"))).rejects.toMatchObject({ status: 400, code: "INVALID_INPUT" });
  });

  it("readJson responde 413 si el cuerpo supera el tope", async () => {
    await expect(readJson(post('{"a":"' + "x".repeat(50) + '"}'), 10)).rejects.toMatchObject({
      status: 413,
      code: "PAYLOAD_TOO_LARGE",
    });
    await expect(readJson(post("{}", { "content-length": "999999999" }))).rejects.toMatchObject({ status: 413 });
  });

  it("handle convierte ApiError en {error, message} y el resto en 500 sin filtrar detalles", async () => {
    const r1 = await handle(async () => {
      throw new ApiError(401, "UNAUTHORIZED", "no");
    });
    expect(r1.status).toBe(401);
    expect(await r1.json()).toEqual({ error: "UNAUTHORIZED", message: "no" });
    expect(r1.headers.get("cache-control")).toBe("no-store");

    const log = vi.spyOn(console, "error").mockImplementation(() => {});
    const r2 = await handle(async () => {
      throw new Error("secreto interno");
    });
    expect(r2.status).toBe(500);
    expect(await r2.json()).toEqual({ error: "SERVER_ERROR", message: "Error interno del servidor" });
    log.mockRestore();
  });
});

describe("crypto", () => {
  it("newDeviceToken tiene prefijo fin_ y no se repite", () => {
    const a = newDeviceToken();
    expect(a).toMatch(/^fin_[A-Za-z0-9_-]{43}$/);
    expect(newDeviceToken()).not.toBe(a);
  });

  it("safeEqualStr compara contenido sin importar el largo", () => {
    expect(safeEqualStr("clave", "clave")).toBe(true);
    expect(safeEqualStr("clave", "clavE")).toBe(false);
    expect(safeEqualStr("a", "aaaaaaaa")).toBe(false);
    expect(sha256("x")).toHaveLength(32);
  });
});
