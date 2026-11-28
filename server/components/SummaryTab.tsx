"use client";

import { useEffect, useState } from "react";
import type { MonthSummary } from "@/lib/types";
import { bankColor, bankName } from "@/lib/types";
import { api } from "@/lib/api";
import { localDateTime, money, monthLabel } from "@/lib/money";
import type { TabProps } from "./Dashboard";
import { BankBadge, EmptyState, ErrorBox, Loading, MonthPicker } from "./ui";

/** "$1,2 M", "$350 mil" para ejes y etiquetas compactas. */
export function short(n: number): string {
  const a = Math.abs(n);
  const s = n < 0 ? "-" : "";
  if (a >= 1e6) return `${s}$${(a / 1e6).toLocaleString("es-CO", { maximumFractionDigits: 1 })} M`;
  if (a >= 1e3) return `${s}$${Math.round(a / 1e3).toLocaleString("es-CO")} mil`;
  return `${s}$${a}`;
}

const MONTH_SHORT = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic"];

export default function SummaryTab({ month, setMonth, version, goReview }: TabProps & { goReview: () => void }) {
  const [data, setData] = useState<MonthSummary | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let alive = true;
    setError("");
    api<MonthSummary>(`/api/admin/summary?month=${month}`)
      .then((d) => alive && setData(d))
      .catch((e) => alive && setError((e as Error).message));
    return () => {
      alive = false;
    };
  }, [month, version]);

  const s = data && data.month === month ? data : null;
  const balance = s ? s.income - s.expense : 0;
  const prev = s?.months[s.months.length - 2];

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-xl font-semibold">Resumen</h2>
        <MonthPicker month={month} onChange={setMonth} />
      </div>
      <ErrorBox msg={error} />
      {!s ? (
        !error && <Loading />
      ) : (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-4 gap-3">
            <Kpi title="Ingresos" value={money(s.income)} color="text-emerald-300" sub={cmp(s.income, prev?.income, true)} />
            <Kpi title="Gastos" value={money(s.expense)} color="text-rose-300" sub={cmp(s.expense, prev?.expense, false)} />
            <Kpi
              title="Balance"
              value={money(balance)}
              color={balance >= 0 ? "text-emerald-300" : "text-rose-300"}
              sub={s.transfer ? `Entre cuentas: ${short(s.transfer)}` : balance >= 0 ? "Vas ahorrando" : "Gastos > ingresos"}
            />
            <button onClick={goReview} className="text-left">
              <Kpi
                title="Por revisar"
                value={String(s.pending)}
                color={s.pending ? "text-amber-300" : "text-slate-300"}
                sub={s.pending ? "Toca para revisarlos →" : "Todo al día ✓"}
              />
            </button>
          </div>

          <div className="grid lg:grid-cols-2 gap-4">
            <Card title="Gastos por categoría">
              <CategoryBars s={s} />
            </Card>
            <div className="space-y-4">
              <Card title="Por banco">
                <BankBars s={s} />
              </Card>
              {s.byCategory.some((c) => c.kind === "INCOME" && c.total > 0) && (
                <Card title="Ingresos por categoría">
                  <ul className="space-y-1.5">
                    {s.byCategory
                      .filter((c) => c.kind === "INCOME" && c.total > 0)
                      .map((c) => (
                        <li key={c.id ?? "none"} className="text-sm">
                          <div className="flex items-center justify-between">
                            <span>
                              {c.icon} {c.name}
                            </span>
                            <span className="tabular-nums text-emerald-300 font-medium">{money(c.total)}</span>
                          </div>
                          {c.concepts.map((x) => (
                            <div key={x.id ?? "none"} className="flex justify-between text-xs text-slate-400 ml-4">
                              <span>↳ {x.name}</span>
                              <span className="tabular-nums">{money(x.total)}</span>
                            </div>
                          ))}
                        </li>
                      ))}
                  </ul>
                </Card>
              )}
            </div>
          </div>

          <Card title={`Día a día · ${monthLabel(month)}`}>
            <DailyChart s={s} />
          </Card>

          <Card title="Últimos 12 meses">
            <MonthsChart s={s} />
          </Card>

          <Card title="Gastos más grandes del mes">
            {s.top.length === 0 ? (
              <EmptyState title="Sin gastos confirmados este mes" />
            ) : (
              <ol className="divide-y divide-white/5">
                {s.top.map((t, i) => (
                  <li key={t.id} className="flex items-center gap-3 py-2">
                    <span className="w-5 text-xs text-slate-500 tabular-nums">{i + 1}</span>
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm">{t.note || t.merchant || "Sin detalle"}</p>
                      <p className="text-xs text-slate-500 flex items-center gap-2">
                        {localDateTime(t.occurredAt).slice(0, 10).split("-").reverse().join("/")} <BankBadge bank={t.bank} />
                        {t.note && t.merchant && <span className="truncate">{t.merchant}</span>}
                      </p>
                    </div>
                    <span className="tabular-nums font-semibold text-rose-300">{money(t.amount)}</span>
                  </li>
                ))}
              </ol>
            )}
          </Card>
        </>
      )}
    </div>
  );
}

function cmp(cur: number, prev: number | undefined, goodUp: boolean): React.ReactNode {
  if (!prev) return <span className="text-slate-500">Sin datos del mes anterior</span>;
  const pct = Math.round(((cur - prev) / prev) * 100);
  if (pct === 0) return <span className="text-slate-500">Igual que el mes anterior</span>;
  const good = pct > 0 === goodUp;
  return (
    <span className={good ? "text-emerald-400" : "text-rose-400"}>
      {pct > 0 ? "▲" : "▼"} {Math.abs(pct)}% vs. mes anterior
    </span>
  );
}

function Kpi({ title, value, color, sub }: { title: string; value: string; color: string; sub: React.ReactNode }) {
  return (
    <div className="card p-4 h-full">
      <p className="text-sm text-slate-400 font-medium">{title}</p>
      <p className={`mt-1 text-xl sm:text-2xl font-bold tabular-nums truncate ${color}`}>{value}</p>
      <p className="mt-1 text-xs">{sub}</p>
    </div>
  );
}

export function Card({ title, children, right }: { title: string; children: React.ReactNode; right?: React.ReactNode }) {
  return (
    <section className="card p-4 sm:p-5">
      <div className="flex items-center justify-between gap-2 mb-3">
        <h3 className="font-semibold">{title}</h3>
        {right}
      </div>
      {children}
    </section>
  );
}

function CategoryBars({ s }: { s: MonthSummary }) {
  const rows = s.byCategory.filter((c) => c.kind === "EXPENSE");
  if (!rows.length) return <EmptyState title="Sin gastos este mes" />;
  const max = Math.max(1, ...rows.map((c) => Math.max(c.total, c.budget ?? 0)));
  return (
    <ul className="space-y-3">
      {rows.map((c) => {
        const over = c.budget !== null && c.total > c.budget;
        return (
          <li key={c.id ?? "none"}>
            <div className="flex items-center justify-between gap-2 text-sm">
              <span className="truncate">
                {c.icon} {c.name}
                <span className="text-slate-500 text-xs"> · {c.count}</span>
              </span>
              <span className={`tabular-nums font-medium ${over ? "text-rose-300" : ""}`}>{money(c.total)}</span>
            </div>
            <div className="relative mt-1 h-2.5 rounded-full bg-white/5">
              <div
                className="absolute inset-y-0 left-0 rounded-full"
                style={{ width: `${(c.total / max) * 100}%`, background: over ? "#f43f5e" : c.color }}
              />
              {c.budget !== null && (
                <div
                  className="absolute -top-1 -bottom-1 w-0.5 bg-white/70 rounded"
                  style={{ left: `calc(${(c.budget / max) * 100}% - 1px)` }}
                  title={`Presupuesto ${money(c.budget)}`}
                />
              )}
            </div>
            {c.concepts.length > 0 && (
              <ul className="mt-1 ml-4 space-y-0.5">
                {c.concepts.map((x) => (
                  <li key={x.id ?? "none"} className="flex justify-between text-xs text-slate-400">
                    <span className="truncate">
                      ↳ {x.name} <span className="text-slate-600">· {x.count}</span>
                    </span>
                    <span className="tabular-nums">{money(x.total)}</span>
                  </li>
                ))}
              </ul>
            )}
            {c.budget !== null && (
              <p className={`mt-0.5 text-xs ${over ? "text-rose-400" : "text-slate-500"}`}>
                {Math.round((c.total / Math.max(1, c.budget)) * 100)}% de {money(c.budget)}
                {over ? ` · te pasaste ${money(c.total - c.budget)}` : ` · quedan ${money(c.budget - c.total)}`}
              </p>
            )}
          </li>
        );
      })}
    </ul>
  );
}

function BankBars({ s }: { s: MonthSummary }) {
  if (!s.byBank.length) return <EmptyState title="Sin movimientos este mes" />;
  const max = Math.max(1, ...s.byBank.map((b) => Math.max(b.expense, b.income)));
  return (
    <ul className="space-y-3">
      {s.byBank.map((b) => (
        <li key={b.bank}>
          <div className="flex items-center justify-between text-sm">
            <span className="flex items-center gap-2">
              <span className="w-2.5 h-2.5 rounded-full" style={{ background: bankColor(b.bank) }} />
              {bankName(b.bank)}
            </span>
            <span className="text-xs tabular-nums">
              <span className="text-rose-300">-{short(b.expense)}</span>
              {b.income > 0 && <span className="text-emerald-300 ml-2">+{short(b.income)}</span>}
            </span>
          </div>
          <div className="mt-1 space-y-0.5">
            <div className="h-1.5 rounded-full bg-rose-400/80" style={{ width: `${(b.expense / max) * 100}%` }} />
            {b.income > 0 && <div className="h-1.5 rounded-full bg-emerald-400/80" style={{ width: `${(b.income / max) * 100}%` }} />}
          </div>
        </li>
      ))}
    </ul>
  );
}

function DailyChart({ s }: { s: MonthSummary }) {
  const W = 640;
  const H = 180;
  const padL = 44;
  const padB = 20;
  const n = s.daily.length;
  const max = Math.max(1, ...s.daily.map((d) => Math.max(d.expense, d.income)));
  const bw = (W - padL) / n;
  const y = (v: number) => (H - padB) * (1 - v / max);
  const ticks = [0, 0.5, 1].map((f) => f * max);
  return (
    <div>
      <svg viewBox={`0 0 ${W} ${H}`} className="w-full h-auto">
        {ticks.map((t) => (
          <g key={t}>
            <line x1={padL} x2={W} y1={y(t)} y2={y(t)} stroke="rgba(255,255,255,0.08)" />
            <text x={padL - 6} y={y(t) + 4} textAnchor="end" fontSize="10" fill="#64748b">
              {short(t)}
            </text>
          </g>
        ))}
        {s.daily.map((d, i) => {
          const x = padL + i * bw;
          return (
            <g key={d.day}>
              <title>{`Día ${d.day}: gastos ${money(d.expense)}${d.income ? `, ingresos ${money(d.income)}` : ""}`}</title>
              <rect x={x} y={0} width={bw} height={H - padB} fill="transparent" />
              {d.income > 0 && (
                <rect x={x + bw * 0.15} y={y(d.income)} width={bw * 0.7} height={H - padB - y(d.income)} rx={2} fill="rgba(52,211,153,0.25)" />
              )}
              {d.expense > 0 && (
                <rect x={x + bw * 0.25} y={y(d.expense)} width={bw * 0.5} height={H - padB - y(d.expense)} rx={2} fill="#fb7185" />
              )}
              {(d.day === 1 || d.day % 5 === 0) && (
                <text x={x + bw / 2} y={H - 5} textAnchor="middle" fontSize="10" fill="#64748b">
                  {d.day}
                </text>
              )}
            </g>
          );
        })}
      </svg>
      <Legend />
    </div>
  );
}

function MonthsChart({ s }: { s: MonthSummary }) {
  const W = 640;
  const H = 200;
  const padL = 44;
  const padB = 22;
  const n = s.months.length;
  const max = Math.max(1, ...s.months.map((m) => Math.max(m.income, m.expense)));
  const gw = (W - padL) / n;
  const y = (v: number) => (H - padB) * (1 - v / max);
  const ticks = [0, 0.5, 1].map((f) => f * max);
  return (
    <div>
      <svg viewBox={`0 0 ${W} ${H}`} className="w-full h-auto">
        {ticks.map((t) => (
          <g key={t}>
            <line x1={padL} x2={W} y1={y(t)} y2={y(t)} stroke="rgba(255,255,255,0.08)" />
            <text x={padL - 6} y={y(t) + 4} textAnchor="end" fontSize="10" fill="#64748b">
              {short(t)}
            </text>
          </g>
        ))}
        {s.months.map((m, i) => {
          const x = padL + i * gw;
          const bw = gw * 0.32;
          const sel = m.month === s.month;
          const mm = Number(m.month.slice(5)) - 1;
          return (
            <g key={m.month}>
              <title>{`${monthLabel(m.month)}: ingresos ${money(m.income)}, gastos ${money(m.expense)}`}</title>
              {sel && <rect x={x + 2} y={0} width={gw - 4} height={H - padB} rx={6} fill="rgba(255,255,255,0.04)" />}
              <rect x={x + gw * 0.16} y={y(m.income)} width={bw} height={H - padB - y(m.income)} rx={2} fill="#34d399" />
              <rect x={x + gw * 0.52} y={y(m.expense)} width={bw} height={H - padB - y(m.expense)} rx={2} fill="#fb7185" />
              <text x={x + gw / 2} y={H - 6} textAnchor="middle" fontSize="10" fill={sel ? "#e2e8f0" : "#64748b"}>
                {MONTH_SHORT[mm]}
                {mm === 0 ? ` ${m.month.slice(2, 4)}` : ""}
              </text>
            </g>
          );
        })}
      </svg>
      <Legend />
    </div>
  );
}

function Legend() {
  return (
    <div className="flex gap-4 text-xs text-slate-400 mt-2">
      <span className="flex items-center gap-1.5">
        <span className="w-2.5 h-2.5 rounded-sm bg-emerald-400" /> Ingresos
      </span>
      <span className="flex items-center gap-1.5">
        <span className="w-2.5 h-2.5 rounded-sm bg-rose-400" /> Gastos
      </span>
    </div>
  );
}
