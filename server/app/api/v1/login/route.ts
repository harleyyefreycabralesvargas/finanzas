import { z } from "zod";
import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { ApiError, clientIp, handle, json, readJson } from "@/lib/http";
import { checkRateLimit, recordFail } from "@/lib/ratelimit";
import { newDeviceToken, safeEqualStr, sha256 } from "@/lib/crypto";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const Body = z.object({ password: z.string().max(500), deviceName: z.string().max(100).optional() });

export async function POST(req: Request) {
  return handle(async () => {
    const adminPw = process.env.ADMIN_PASSWORD;
    if (!adminPw) throw new ApiError(500, "NOT_CONFIGURED", "Falta ADMIN_PASSWORD en el servidor");
    await ensureSchema();
    const ip = clientIp(req);
    await checkRateLimit(ip);

    const parsed = Body.safeParse(await readJson(req));
    if (!parsed.success || !safeEqualStr(parsed.data.password, adminPw)) {
      await recordFail(ip);
      throw new ApiError(401, "BAD_CREDENTIALS", "Contraseña incorrecta");
    }
    const token = newDeviceToken();
    await sql`INSERT INTO devices (name, token_hash, last_seen) VALUES (${parsed.data.deviceName ?? null}, ${sha256(token)}, now())`;
    return json({ token });
  });
}
