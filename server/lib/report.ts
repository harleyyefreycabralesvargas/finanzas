import { ApiError } from "./http";
import { buildCsv } from "./csv";
import { currentMonth, localDateTime, money, monthLabel, shiftMonth } from "./money";
import { allCategories, allConcepts, computeSummary, confirmedTransactions, fullHistory, type MonthTotal } from "./summary";
import { bankName, type MonthSummary } from "./types";

export const DEFAULT_FROM = "Mis Finanzas <onboarding@resend.dev>";

export function reportConfig() {
  return {
    apiKey: process.env.RESEND_API_KEY || "",
    to: process.env.REPORT_EMAIL || "",
    from: process.env.REPORT_FROM || DEFAULT_FROM,
  };
}

/** Mes anterior al actual, en hora de Colombia. */
export const previousMonth = (now = Date.now()) => shiftMonth(currentMonth(now), -1);

const esc = (s: string) =>
  s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");

const cap = (s: string) => s.charAt(0).toUpperCase() + s.slice(1);

// ---------------- Plantilla HTML (estilos en línea, tablas, tema claro para Gmail) ----------------

const C = {
  bg: "#f1f5f9",
  card: "#ffffff",
  text: "#0f172a",
  muted: "#64748b",
  border: "#e2e8f0",
  green: "#059669",
  red: "#e11d48",
  indigo: "#4f46e5",
};
const FONT = "font-family:-apple-system,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;";

function section(title: string, body: string): string {
  return `
<tr><td style="padding:0 0 16px 0;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:${C.card};border:1px solid ${C.border};border-radius:12px;">
    <tr><td style="padding:18px 20px 6px 20px;${FONT}font-size:16px;font-weight:700;color:${C.text};">${title}</td></tr>
    <tr><td style="padding:6px 20px 18px 20px;${FONT}font-size:14px;color:${C.text};">${body}</td></tr>
  </table>
</td></tr>`;
}

function delta(cur: number, prev: number, goodWhenUp: boolean): string {
  if (prev === 0) return `<span style="color:${C.muted};">sin datos del mes anterior</span>`;
  const pct = Math.round(((cur - prev) / prev) * 100);
  if (pct === 0) return `<span style="color:${C.muted};">igual que el mes anterior</span>`;
  const up = pct > 0;
  const good = up === goodWhenUp;
  return `<span style="color:${good ? C.green : C.red};">${up ? "▲" : "▼"} ${Math.abs(pct)}% vs. mes anterior (${money(prev)})</span>`;
}

function bar(pct: number, color: string): string {
  const w = Math.max(0, Math.min(100, Math.round(pct)));
  return `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#e2e8f0;border-radius:6px;"><tr>
    ${w > 0 ? `<td width="${w}%" style="background:${color};height:8px;border-radius:6px;font-size:0;line-height:0;">&nbsp;</td>` : ""}
    ${w < 100 ? `<td style="height:8px;font-size:0;line-height:0;">&nbsp;</td>` : ""}
  </tr></table>`;
}

const th = (s: string, align = "left") =>
  `<th align="${align}" style="${FONT}font-size:12px;color:${C.muted};font-weight:600;text-transform:uppercase;padding:6px 8px;border-bottom:1px solid ${C.border};">${s}</th>`;
const td = (s: string, align = "left", extra = "") =>
  `<td align="${align}" style="${FONT}font-size:14px;color:${C.text};padding:7px 8px;border-bottom:1px solid ${C.border};${extra}">${s}</td>`;

export function renderReportHtml(s: MonthSummary, history: MonthTotal[]): string {
  const label = monthLabel(s.month);
  const prev = s.months[s.months.length - 2] ?? { income: 0, expense: 0 };
  const balance = s.income - s.expense;

  const kpi = (title: string, value: number, color: string, sub: string) => `
    <td width="33%" valign="top" style="padding:6px;">
      <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:${C.card};border:1px solid ${C.border};border-radius:12px;">
        <tr><td style="padding:14px 14px 4px 14px;${FONT}font-size:12px;color:${C.muted};text-transform:uppercase;font-weight:600;">${title}</td></tr>
        <tr><td style="padding:0 14px 4px 14px;${FONT}font-size:20px;font-weight:800;color:${color};">${money(value)}</td></tr>
        <tr><td style="padding:0 14px 14px 14px;${FONT}font-size:12px;">${sub}</td></tr>
      </table>
    </td>`;

  const kpis = `
<tr><td style="padding:0 0 10px 0;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0"><tr>
    ${kpi("Ingresos", s.income, C.green, delta(s.income, prev.income, true))}
    ${kpi("Gastos", s.expense, C.red, delta(s.expense, prev.expense, false))}
    ${kpi("Balance", balance, balance >= 0 ? C.green : C.red, `<span style="color:${C.muted};">${balance >= 0 ? "Ahorraste este mes 🎉" : "Gastaste más de lo que entró"}</span>`)}
  </tr></table>
</td></tr>`;

  // Gastos por categoría
  const expCats = s.byCategory.filter((c) => c.kind === "EXPENSE");
  const maxCat = Math.max(1, ...expCats.map((c) => Math.max(c.total, c.budget ?? 0)));
  const overs = expCats.filter((c) => c.budget !== null && c.total > c.budget);
  let catBody = expCats.length
    ? expCats
        .map((c) => {
          const over = c.budget !== null && c.total > c.budget;
          const pct = c.budget ? (c.total / c.budget) * 100 : (c.total / maxCat) * 100;
          const budgetTxt =
            c.budget !== null
              ? `<span style="color:${over ? C.red : C.muted};font-size:12px;">${Math.round((c.total / Math.max(1, c.budget)) * 100)}% de ${money(c.budget)}${over ? ` · ⚠️ te pasaste ${money(c.total - c.budget)}` : ""}</span>`
              : `<span style="color:${C.muted};font-size:12px;">${c.count} mov. · sin presupuesto</span>`;
          return `<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="margin:0 0 12px 0;">
            <tr><td style="${FONT}font-size:14px;color:${C.text};">${esc(c.icon)} ${esc(c.name)}</td>
                <td align="right" style="${FONT}font-size:14px;font-weight:700;color:${over ? C.red : C.text};">${money(c.total)}</td></tr>
            <tr><td colspan="2" style="padding:4px 0 2px 0;">${bar(pct, over ? C.red : c.color)}</td></tr>
            <tr><td colspan="2" style="${FONT}">${budgetTxt}</td></tr>
            ${c.concepts
              .map(
                (x) =>
                  `<tr><td style="${FONT}font-size:13px;color:${C.muted};padding:3px 0 0 18px;">↳ ${esc(x.name)} <span style="font-size:11px;">(${x.count})</span></td><td align="right" style="${FONT}font-size:13px;color:${C.muted};padding-top:3px;">${money(x.total)}</td></tr>`,
              )
              .join("")}
          </table>`;
        })
        .join("")
    : `<p style="color:${C.muted};margin:0;">No hubo gastos registrados este mes.</p>`;
  if (overs.length) {
    catBody =
      `<p style="margin:0 0 14px 0;padding:10px 12px;background:#fff1f2;border:1px solid #fecdd3;border-radius:8px;color:${C.red};${FONT}font-size:13px;">⚠️ Superaste el presupuesto en ${overs.length} categoría${overs.length > 1 ? "s" : ""}: ${overs.map((c) => esc(c.name)).join(", ")}.</p>` +
      catBody;
  }

  // Ingresos por categoría
  const incCats = s.byCategory.filter((c) => c.kind === "INCOME" && c.total > 0);
  const incBody = incCats.length
    ? `<table role="presentation" width="100%" cellpadding="0" cellspacing="0">${incCats
        .map(
          (c) =>
            `<tr>${td(`${esc(c.icon)} ${esc(c.name)}`)}${td(money(c.total), "right", `color:${C.green};font-weight:700;`)}</tr>` +
            c.concepts
              .map((x) => `<tr>${td(`↳ ${esc(x.name)}`, "left", `color:${C.muted};font-size:13px;padding-left:24px;`)}${td(money(x.total), "right", `color:${C.muted};font-size:13px;`)}</tr>`)
              .join(""),
        )
        .join("")}</table>`
    : "";

  // Por banco
  const bankBody = s.byBank.length
    ? `<table role="presentation" width="100%" cellpadding="0" cellspacing="0">
        <tr>${th("Banco")}${th("Gastos", "right")}${th("Ingresos", "right")}</tr>
        ${s.byBank.map((b) => `<tr>${td(esc(bankName(b.bank)))}${td(money(b.expense), "right")}${td(money(b.income), "right")}</tr>`).join("")}
      </table>`
    : `<p style="color:${C.muted};margin:0;">Sin movimientos.</p>`;

  // Top gastos
  const topBody = s.top.length
    ? `<table role="presentation" width="100%" cellpadding="0" cellspacing="0">
        <tr>${th("Fecha")}${th("Detalle")}${th("Monto", "right")}</tr>
        ${s.top
          .map(
            (t) =>
              `<tr>${td(localDateTime(t.occurredAt).slice(5, 10).split("-").reverse().join("/"), "left", "white-space:nowrap;color:" + C.muted + ";")}${td(
                `${esc(t.note || t.merchant || "Sin detalle")}<br><span style="color:${C.muted};font-size:12px;">${esc([t.note ? t.merchant : null, bankName(t.bank)].filter(Boolean).join(" · "))}</span>`,
              )}${td(money(t.amount), "right", "font-weight:700;white-space:nowrap;")}</tr>`,
          )
          .join("")}
      </table>`
    : `<p style="color:${C.muted};margin:0;">Sin gastos.</p>`;

  const pendingBlock = s.pending
    ? `<tr><td style="padding:0 0 16px 0;"><table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:#fffbeb;border:1px solid #fde68a;border-radius:12px;"><tr><td style="padding:14px 20px;${FONT}font-size:14px;color:#92400e;">🔎 Tienes <b>${s.pending}</b> movimiento${s.pending > 1 ? "s" : ""} por revisar. Confírmalos en la app o en el panel para que cuenten en tus reportes.</td></tr></table></td></tr>`
    : "";

  // Histórico completo
  const allIncome = history.reduce((a, m) => a + m.income, 0);
  const allExpense = history.reduce((a, m) => a + m.expense, 0);
  const histBody = history.length
    ? `<table role="presentation" width="100%" cellpadding="0" cellspacing="0">
        <tr>${th("Mes")}${th("Ingresos", "right")}${th("Gastos", "right")}${th("Balance", "right")}</tr>
        ${history
          .map((m) => {
            const b = m.income - m.expense;
            const bold = m.month === s.month ? "font-weight:700;background:#f8fafc;" : "";
            return `<tr>${td(cap(monthLabel(m.month)), "left", bold)}${td(money(m.income), "right", bold)}${td(money(m.expense), "right", bold)}${td(money(b), "right", `${bold}color:${b >= 0 ? C.green : C.red};`)}</tr>`;
          })
          .join("")}
        <tr>${td("<b>Total</b>", "left", "background:#f1f5f9;")}${td(`<b>${money(allIncome)}</b>`, "right", "background:#f1f5f9;")}${td(`<b>${money(allExpense)}</b>`, "right", "background:#f1f5f9;")}${td(`<b>${money(allIncome - allExpense)}</b>`, "right", `background:#f1f5f9;color:${allIncome - allExpense >= 0 ? C.green : C.red};`)}</tr>
      </table>
      <p style="margin:12px 0 0 0;color:${C.muted};font-size:12px;${FONT}">Promedio mensual: ingresos ${money(Math.round(allIncome / history.length))} · gastos ${money(Math.round(allExpense / history.length))} (${history.length} mes${history.length > 1 ? "es" : ""}).</p>`
    : `<p style="color:${C.muted};margin:0;">Aún no hay movimientos confirmados.</p>`;

  return `<!doctype html>
<html lang="es"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Resumen de ${label}</title></head>
<body style="margin:0;padding:0;background:${C.bg};">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:${C.bg};"><tr><td align="center" style="padding:24px 12px;">
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="max-width:640px;">
  <tr><td style="padding:0 0 18px 0;">
    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" style="background:linear-gradient(135deg,#059669,#4f46e5);background-color:#059669;border-radius:14px;">
      <tr><td style="padding:22px 22px;${FONT}color:#ffffff;">
        <div style="font-size:13px;opacity:.85;">💰 Mis Finanzas</div>
        <div style="font-size:24px;font-weight:800;margin-top:4px;">Resumen de ${cap(label)}</div>
        <div style="font-size:13px;opacity:.85;margin-top:4px;">Solo se cuentan movimientos confirmados. Las transferencias entre tus cuentas (${money(s.transfer)}) no suman como gasto ni ingreso.</div>
      </td></tr>
    </table>
  </td></tr>
  ${kpis}
  ${pendingBlock}
  ${section("Gastos por categoría", catBody)}
  ${incBody ? section("Ingresos por categoría", incBody) : ""}
  ${section("Por banco", bankBody)}
  ${section("Top 10 gastos del mes", topBody)}
  ${section("Histórico completo", histBody)}
  <tr><td style="padding:4px 8px 0 8px;${FONT}font-size:12px;color:${C.muted};text-align:center;">
    Adjuntos: movimientos de ${label} y el histórico completo en CSV (ábrelos con Excel o Google Sheets).<br>
    Enviado automáticamente el día 1 de cada mes.
  </td></tr>
</table>
</td></tr></table>
</body></html>`;
}

// ---------------- Envío ----------------

export async function sendMonthlyReport(month: string): Promise<{ id: string | null; to: string }> {
  const cfg = reportConfig();
  const missing = [!cfg.apiKey && "RESEND_API_KEY", !cfg.to && "REPORT_EMAIL"].filter(Boolean);
  if (missing.length) {
    throw new ApiError(
      500,
      "NOT_CONFIGURED",
      `No se puede enviar el reporte: falta configurar ${missing.join(" y ")} en las variables de entorno del servidor.`,
    );
  }

  const [summary, history, cats, cons, monthTxs, allTxs] = await Promise.all([
    computeSummary(month),
    fullHistory(month),
    allCategories(),
    allConcepts(),
    confirmedTransactions(month),
    confirmedTransactions(),
  ]);

  const html = renderReportHtml(summary, history);
  const b64 = (s: string) => Buffer.from(s, "utf-8").toString("base64");

  const r = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: { Authorization: `Bearer ${cfg.apiKey}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      from: cfg.from,
      to: cfg.to.split(",").map((s) => s.trim()).filter(Boolean),
      subject: `💰 Tu resumen de ${monthLabel(month)}`,
      html,
      attachments: [
        { filename: `movimientos-${month}.csv`, content: b64(buildCsv(monthTxs, cats, cons)) },
        { filename: "historico-completo.csv", content: b64(buildCsv(allTxs, cats, cons)) },
      ],
    }),
  });
  const j = (await r.json().catch(() => ({}))) as { id?: string; message?: string; error?: string };
  if (!r.ok) {
    throw new ApiError(
      502,
      "EMAIL_FAILED",
      `Resend rechazó el envío (${r.status}): ${j.message || j.error || "error desconocido"}. Revisa RESEND_API_KEY, REPORT_EMAIL y REPORT_FROM.`,
    );
  }
  return { id: j.id ?? null, to: cfg.to };
}
