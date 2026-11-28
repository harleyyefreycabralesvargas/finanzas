import type { NextRequest } from "next/server";
import { ensureSchema } from "@/lib/schema";
import { handle, invalidInput } from "@/lib/http";
import { requireAdmin } from "@/lib/admin";
import { MONTH_RE } from "@/lib/money";
import { buildCsv } from "@/lib/csv";
import { allCategories, allConcepts, confirmedTransactions } from "@/lib/summary";

export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/** CSV de movimientos confirmados: ?month=AAAA-MM o, sin mes, todo el histórico. */
export async function GET(req: NextRequest) {
  return handle(async () => {
    await requireAdmin(req);
    await ensureSchema();
    const month = req.nextUrl.searchParams.get("month") || "";
    if (month && !MONTH_RE.test(month)) throw invalidInput("Mes inválido (usa AAAA-MM)");
    const [cats, cons, txs] = await Promise.all([allCategories(), allConcepts(), confirmedTransactions(month || undefined)]);
    const filename = month ? `movimientos-${month}.csv` : "historico-completo.csv";
    return new Response(buildCsv(txs, cats, cons), {
      headers: {
        "Content-Type": "text/csv; charset=utf-8",
        "Content-Disposition": `attachment; filename="${filename}"`,
        "Cache-Control": "no-store",
      },
    });
  });
}
