import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { ApiError, handle, json } from "@/lib/http";
import { safeEqualStr } from "@/lib/crypto";
import { previousMonth, sendMonthlyReport } from "@/lib/report";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";
export const maxDuration = 60;

/** Cron de Vercel (día 1, 8:00 a.m. Colombia): reporte del mes anterior. Idempotente por mes. */
export async function GET(req: Request) {
  return handle(async () => {
    const secret = process.env.CRON_SECRET;
    if (!secret) throw new ApiError(500, "NOT_CONFIGURED", "Falta CRON_SECRET en el servidor");
    const auth = req.headers.get("authorization") ?? "";
    if (!safeEqualStr(auth, `Bearer ${secret}`)) throw new ApiError(401, "UNAUTHORIZED", "No autorizado");

    await ensureSchema();
    const month = previousMonth();
    const [done] = await sql<{ month: string }[]>`SELECT month FROM reports WHERE month = ${month}`;
    if (done) return json({ ok: true, skipped: true, month, message: "El reporte de este mes ya se había enviado" });

    const r = await sendMonthlyReport(month);
    await sql`INSERT INTO reports (month) VALUES (${month}) ON CONFLICT (month) DO NOTHING`;
    return json({ ok: true, month, to: r.to, id: r.id });
  });
}
