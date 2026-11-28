import type { NextRequest } from "next/server";
import { ensureSchema } from "@/lib/schema";
import { handle, invalidInput, json } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { currentMonth, MONTH_RE } from "@/lib/money";
import { computeSummary } from "@/lib/summary";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

export async function GET(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const month = req.nextUrl.searchParams.get("month") || currentMonth();
    if (!MONTH_RE.test(month)) throw invalidInput("Mes inválido (usa AAAA-MM)");
    return json(await computeSummary(month));
  });
}
