import { NextResponse } from "next/server";

export function json(data: unknown, status = 200, headers?: Record<string, string>) {
  return NextResponse.json(data, { status, headers: { "Cache-Control": "no-store", ...headers } });
}

export function fail(status: number, error: string, message: string, headers?: Record<string, string>) {
  return json({ error, message }, status, headers);
}

/** Error que los handlers lanzan y `handle` convierte en respuesta `{error, message}`. */
export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public headers?: Record<string, string>,
  ) {
    super(message);
  }
}

export const invalidInput = (msg = "Datos inválidos") => new ApiError(400, "INVALID_INPUT", msg);

export async function handle(fn: () => Promise<Response>): Promise<Response> {
  try {
    return await fn();
  } catch (e) {
    if (e instanceof ApiError) return fail(e.status, e.code, e.message, e.headers);
    console.error(e);
    return fail(500, "SERVER_ERROR", "Error interno del servidor");
  }
}

/** Tope por defecto del cuerpo JSON (Vercel ya corta en 4,5 MB; aquí se responde 413 con un mensaje claro). */
export const MAX_JSON_BYTES = 1_000_000;

export async function readJson(req: Request, maxBytes = MAX_JSON_BYTES): Promise<unknown> {
  const declared = Number(req.headers.get("content-length") ?? 0);
  if (declared > maxBytes) throw new ApiError(413, "PAYLOAD_TOO_LARGE", "El cuerpo de la petición es demasiado grande");
  let text: string;
  try {
    text = await req.text();
  } catch {
    throw invalidInput("No se pudo leer el cuerpo de la petición");
  }
  if (Buffer.byteLength(text) > maxBytes) {
    throw new ApiError(413, "PAYLOAD_TOO_LARGE", "El cuerpo de la petición es demasiado grande");
  }
  try {
    return JSON.parse(text);
  } catch {
    throw invalidInput("El cuerpo debe ser JSON válido");
  }
}

export function clientIp(req: Request): string {
  const xff = req.headers.get("x-forwarded-for");
  if (xff) return xff.split(",")[0].trim() || "unknown";
  return req.headers.get("x-real-ip") || "unknown";
}

export const UUID_RE = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
