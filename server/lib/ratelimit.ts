import { sql } from "./db";
import { ApiError } from "./http";

const PER_IP = 10;
const WINDOW_MIN = 15;

/** Lanza 429 si la IP acumuló demasiados fallos de contraseña recientes. */
export async function checkRateLimit(ip: string): Promise<void> {
  const [row] = await sql<{ n: number }[]>`
    SELECT count(*)::int AS n FROM auth_fails
    WHERE ip = ${ip} AND at > now() - make_interval(mins => ${WINDOW_MIN}::int)`;
  if (row.n >= PER_IP) {
    throw new ApiError(429, "TOO_MANY_ATTEMPTS", "Demasiados intentos fallidos. Espera unos minutos e inténtalo de nuevo.", {
      "Retry-After": String(WINDOW_MIN * 60),
    });
  }
}

export async function recordFail(ip: string): Promise<void> {
  await sql`INSERT INTO auth_fails (ip, at) VALUES (${ip}, now())`;
  await sql`DELETE FROM auth_fails WHERE at < now() - interval '1 day'`;
}
