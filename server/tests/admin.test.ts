import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import type { NextRequest } from "next/server";
import { requireAdmin } from "@/lib/admin";
import { ApiError } from "@/lib/http";
import { createSessionToken, isAdminRequest, SESSION_COOKIE, sessionSecret, verifySessionToken } from "@/lib/session";

const SECRET = "secreto-de-prueba-0123456789";

/** Petición falsa con solo lo que usa `isAdminRequest`: las cookies. */
function reqConCookie(value?: string): NextRequest {
  return {
    cookies: { get: (n: string) => (n === SESSION_COOKIE && value !== undefined ? { value } : undefined) },
  } as unknown as NextRequest;
}

beforeEach(() => {
  vi.stubEnv("SESSION_SECRET", SECRET);
  vi.stubEnv("ADMIN_PASSWORD", "");
});
afterEach(() => {
  vi.unstubAllEnvs();
  vi.useRealTimers();
});

describe("requireAdmin (segunda barrera)", () => {
  it("rechaza con 401 UNAUTHORIZED si no hay cookie", async () => {
    const err = await requireAdmin(reqConCookie()).catch((e) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect(err.status).toBe(401);
    expect(err.code).toBe("UNAUTHORIZED");
    expect(err.message).toBe("Sesión de administrador requerida");
  });

  it("rechaza una cookie con firma mala", async () => {
    const t = await createSessionToken(SECRET);
    const malo = t.slice(0, -2) + (t.endsWith("AA") ? "BB" : "AA");
    await expect(requireAdmin(reqConCookie(malo))).rejects.toMatchObject({ status: 401 });
  });

  it("rechaza una cookie firmada con otro secreto", async () => {
    const t = await createSessionToken("otro-secreto-distinto");
    await expect(requireAdmin(reqConCookie(t))).rejects.toMatchObject({ status: 401 });
  });

  it("rechaza basura que no tiene 3 partes", async () => {
    await expect(requireAdmin(reqConCookie("abc"))).rejects.toMatchObject({ status: 401 });
  });

  it("acepta una sesión válida (resuelve sin valor)", async () => {
    const t = await createSessionToken(SECRET);
    await expect(requireAdmin(reqConCookie(t))).resolves.toBeUndefined();
  });

  it("rechaza todo si el servidor no tiene secreto ni contraseña", async () => {
    const t = await createSessionToken(SECRET);
    vi.stubEnv("SESSION_SECRET", "");
    vi.stubEnv("ADMIN_PASSWORD", "");
    await expect(requireAdmin(reqConCookie(t))).rejects.toMatchObject({ status: 401 });
  });
});

describe("sesión", () => {
  it("verifySessionToken exige token y secreto", async () => {
    expect(await verifySessionToken(undefined, SECRET)).toBe(false);
    expect(await verifySessionToken("a.b.c", null)).toBe(false);
  });

  it("un token vencido no es válido", async () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-01-01T00:00:00Z"));
    const t = await createSessionToken(SECRET);
    expect(await verifySessionToken(t, SECRET)).toBe(true);
    vi.setSystemTime(new Date("2026-01-09T00:00:00Z")); // pasaron 8 días > 7
    expect(await verifySessionToken(t, SECRET)).toBe(false);
  });

  it("sessionSecret usa SESSION_SECRET o deriva de ADMIN_PASSWORD", async () => {
    expect(await sessionSecret()).toBe(SECRET);
    vi.stubEnv("SESSION_SECRET", "");
    vi.stubEnv("ADMIN_PASSWORD", "clave-x");
    const derivado = await sessionSecret();
    expect(derivado).toBeTruthy();
    expect(derivado).not.toBe("clave-x");
    expect(await sessionSecret()).toBe(derivado); // determinista
    vi.stubEnv("ADMIN_PASSWORD", "");
    expect(await sessionSecret()).toBeNull();
  });

  it("isAdminRequest coincide con requireAdmin", async () => {
    const t = await createSessionToken(SECRET);
    expect(await isAdminRequest(reqConCookie(t))).toBe(true);
    expect(await isAdminRequest(reqConCookie())).toBe(false);
  });
});
