import type { NextRequest } from "next/server";
import { z } from "zod";
import { sql } from "@/lib/db";
import { ensureSchema } from "@/lib/schema";
import { handle, invalidInput, json } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { MONTH_RE } from "@/lib/money";
import { previousMonth, reportConfig, sendMonthlyReport } from "@/lib/report";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";
export const maxDuration = 60;

/** Estado de la configuración del reporte mensual. */
export async function GET(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const cfg = reportConfig();
    const [last] = await sql<{ month: string; sent_at: Date }[]>`
      SELECT month, sent_at FROM reports ORDER BY sent_at DESC LIMIT 1`;
    return json({
      configured: Boolean(cfg.apiKey && cfg.to),
      hasApiKey: Boolean(cfg.apiKey),
      email: cfg.to || null,
      from: cfg.from,
      lastSent: last ? { month: last.month, at: new Date(last.sent_at).getTime() } : null,
    });
  });
}

const Body = z.object({ month: z.string().regex(MONTH_RE).optional() });

/** Envía el reporte ya (prueba). No se registra en `reports`, para no bloquear el envío automático. */
export async function POST(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    // Cuerpo opcional: sin cuerpo = mes anterior.
    const text = (await req.text()).trim();
    let body: unknown = {};
    if (text) {
      try {
        body = JSON.parse(text);
      } catch {
        throw invalidInput("El cuerpo debe ser JSON válido");
      }
    }
    const parsed = Body.safeParse(body);
    if (!parsed.success) throw invalidInput("Mes inválido (usa AAAA-MM)");
    const month = parsed.data.month ?? previousMonth();
    const r = await sendMonthlyReport(month);
    return json({ ok: true, month, to: r.to, id: r.id });
  });
}
