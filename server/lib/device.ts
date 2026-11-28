import { sql } from "./db";
import { ApiError } from "./http";
import { sha256 } from "./crypto";

/** Autentica la app móvil por "Authorization: Bearer fin_..." y devuelve el id del dispositivo. */
export async function requireDevice(req: Request): Promise<string> {
  const h = req.headers.get("authorization") ?? "";
  const token = h.startsWith("Bearer ") ? h.slice(7).trim() : "";
  if (!token) throw new ApiError(401, "UNAUTHORIZED", "Falta el token del dispositivo");
  const [d] = await sql<{ id: string }[]>`
    UPDATE devices SET last_seen = now() WHERE token_hash = ${sha256(token)} RETURNING id`;
  if (!d) throw new ApiError(401, "UNAUTHORIZED", "Sesión inválida. Vuelve a iniciar sesión.");
  return d.id;
}
