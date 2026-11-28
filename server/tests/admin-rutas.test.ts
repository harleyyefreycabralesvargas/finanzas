import { readdirSync, readFileSync, statSync } from "node:fs";
import path from "node:path";
import { NextRequest } from "next/server";
import { describe, expect, it, vi } from "vitest";

// Cualquier uso de la base de datos fallaría: sin sesión, ningún handler admin debe llegar a ella.
const usos = vi.hoisted(() => ({ n: 0 }));
vi.mock("@/lib/db", () => {
  const explota = () => {
    usos.n++;
    throw new Error("la base de datos no debe usarse sin sesión de administrador");
  };
  return { sql: Object.assign(explota, { json: explota, begin: explota, unsafe: explota }) };
});

// Guardia estática: cada handler de /api/admin/** debe llamar a requireAdmin antes de hacer cualquier otra cosa.
const RAIZ = path.resolve(__dirname, "../app/api/admin");

function rutas(dir: string): string[] {
  return readdirSync(dir).flatMap((n) => {
    const p = path.join(dir, n);
    return statSync(p).isDirectory() ? rutas(p) : n === "route.ts" ? [p] : [];
  });
}

describe("segunda barrera en /api/admin/**", () => {
  it("encuentra las rutas admin", () => {
    expect(archivos.length).toBeGreaterThanOrEqual(9);
  });

  it.each(archivos.map((f) => [path.relative(RAIZ, f).replace(/\\/g, "/"), f]))("%s llama a requireAdmin primero", (_n, f) => {
    const src = readFileSync(f, "utf8");
    const handlers = [...src.matchAll(/export async function (GET|POST|PUT|PATCH|DELETE)\b[^{]*\{([\s\S]*?)(?=\nexport |\n*$)/g)];
    expect(handlers.length).toBeGreaterThan(0);
    for (const [, metodo, cuerpo] of handlers) {
      // La primera sentencia con efecto dentro del handler debe ser la verificación.
      const iAdmin = cuerpo.indexOf("requireAdmin(req)");
      expect(iAdmin, `${metodo} sin requireAdmin`).toBeGreaterThanOrEqual(0);
      for (const otra of ["ensureSchema(", "readJson(", "sql`", "await params"]) {
        const i = cuerpo.indexOf(otra);
        if (i >= 0) expect(iAdmin, `${metodo}: ${otra} antes de requireAdmin`).toBeLessThan(i);
      }
    }
  });
});

const archivos = rutas(RAIZ);

describe("segunda barrera en /api/admin/** (en ejecución, sin sesión)", () => {
  const METODOS = ["GET", "POST", "PUT", "PATCH", "DELETE"] as const;

  it.each(archivos.map((f) => [path.relative(RAIZ, f).replace(/\\/g, "/"), f]))("%s responde 401 sin cookie y no toca la base", async (nombre, f) => {
    const mod = (await import(/* @vite-ignore */ f)) as Record<string, unknown>;
    const exportados = METODOS.filter((m) => typeof mod[m] === "function");
    expect(exportados.length).toBeGreaterThan(0);
    for (const m of exportados) {
      const r = await (mod[m] as (req: NextRequest, ctx: unknown) => Promise<Response>)(
        new NextRequest("http://x/api/admin/x", { method: m, headers: { "content-type": "application/json" }, body: m === "GET" ? undefined : "{}" }),
        { params: Promise.resolve({ id: "11111111-1111-4111-8111-111111111111" }) },
      );
      expect(r.status, `${m} ${nombre}`).toBe(401);
      expect(await r.json()).toMatchObject({ error: "UNAUTHORIZED" });
    }
    expect(usos.n).toBe(0);
  });
});
