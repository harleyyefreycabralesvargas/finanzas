import { NextResponse } from "next/server";
import { z } from "zod";
import { ensureSchema } from "@/lib/schema";
import { ApiError, clientIp, handle, readJson } from "@/lib/http";
import { checkRateLimit, recordFail } from "@/lib/ratelimit";
import { safeEqualStr } from "@/lib/crypto";
import { SESSION_COOKIE, SESSION_MAX_AGE_S, createSessionToken, sessionSecret } from "@/lib/session";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

const Body = z.object({ password: z.string().max(500) });

export async function POST(req: Request) {
  return handle(async () => {
    const adminPw = process.env.ADMIN_PASSWORD;
    const secret = await sessionSecret();
    if (!adminPw || !secret) throw new ApiError(500, "NOT_CONFIGURED", "Falta la variable ADMIN_PASSWORD en el servidor");

    await ensureSchema();
    const ip = clientIp(req);
    await checkRateLimit(ip);

    const parsed = Body.safeParse(await readJson(req));
    const pw = parsed.success ? parsed.data.password : "";
    if (!safeEqualStr(pw, adminPw)) {
      await recordFail(ip);
      throw new ApiError(401, "BAD_CREDENTIALS", "Contraseña incorrecta");
    }

    const res = NextResponse.json({ ok: true }, { headers: { "Cache-Control": "no-store" } });
    const https = new URL(req.url).protocol === "https:" || req.headers.get("x-forwarded-proto") === "https";
    res.cookies.set(SESSION_COOKIE, await createSessionToken(secret), {
      httpOnly: true,
      secure: https,
      sameSite: "lax",
      path: "/",
      maxAge: SESSION_MAX_AGE_S,
    });
    return res;
  });
}
