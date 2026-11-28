"use client";

import { useEffect, useMemo, useState } from "react";
import type { Transaction } from "@/lib/types";
import { BANKS, TYPE_LABEL } from "@/lib/types";
import { api } from "@/lib/api";
import { localDateTime, money } from "@/lib/money";
import type { TabProps } from "./Dashboard";
import TxModal, { categoryOf, STATUS_LABEL } from "./TxModal";
import { BankBadge, EmptyState, ErrorBox, Loading, MonthPicker } from "./ui";

const WEEKDAYS = ["domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado"];
const MONTHS = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];

function dayTitle(day: string): string {
  const [y, m, d] = day.split("-").map(Number);
  const wd = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
  return `${WEEKDAYS[wd]} ${d} de ${MONTHS[m - 1]}`;
}

export default function TransactionsTab({ cats, concepts, month, setMonth, version, onChanged }: TabProps) {
  const [allMonths, setAllMonths] = useState(false);
  const [type, setType] = useState("");
  const [bank, setBank] = useState("");
  const [categoryId, setCategoryId] = useState("");
  const [status, setStatus] = useState("");
  const [q, setQ] = useState("");
  const [qDebounced, setQDebounced] = useState("");
  const [txs, setTxs] = useState<Transaction[] | null>(null);
  const [error, setError] = useState("");
  const [editing, setEditing] = useState<Transaction | "new" | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    const t = setTimeout(() => setQDebounced(q), 300);
    return () => clearTimeout(t);
  }, [q]);

  const query = useMemo(() => {
    const p = new URLSearchParams();
    if (!allMonths) p.set("month", month);
    if (type) p.set("type", type);
    if (bank) p.set("bank", bank);
    if (categoryId) p.set("categoryId", categoryId);
    if (status) p.set("status", status);
    if (qDebounced.trim()) p.set("q", qDebounced.trim());
    return p.toString();
  }, [allMonths, month, type, bank, categoryId, status, qDebounced]);

  useEffect(() => {
    let alive = true;
    setTxs(null);
    setError("");
    api<{ transactions: Transaction[] }>(`/api/admin/transactions?${query}`)
      .then((j) => alive && setTxs(j.transactions))
      .catch((e) => alive && setError((e as Error).message));
    return () => {
      alive = false;
    };
  }, [query, version, reload]);

  const groups = useMemo(() => {
    const out: { day: string; items: Transaction[]; net: number }[] = [];
    for (const t of txs ?? []) {
      const day = localDateTime(t.occurredAt).slice(0, 10);
      let g = out[out.length - 1];
      if (!g || g.day !== day) out.push((g = { day, items: [], net: 0 }));
      g.items.push(t);
      if (t.status === "CONFIRMED") g.net += t.type === "EXPENSE" ? -t.amount : t.type === "INCOME" ? t.amount : 0;
    }
    return out;
  }, [txs]);

  const totals = useMemo(() => {
    let inc = 0;
    let exp = 0;
    for (const t of txs ?? []) {
      if (t.status !== "CONFIRMED") continue;
      if (t.type === "INCOME") inc += t.amount;
      if (t.type === "EXPENSE") exp += t.amount;
    }
    return { inc, exp };
  }, [txs]);

  const filtersOn = type || bank || categoryId || status || q;

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-xl font-semibold">Movimientos</h2>
        <div className="flex flex-wrap gap-2">
          <a className="btn" href={`/api/admin/export?month=${month}`} download>
            ⬇ CSV del mes
          </a>
          <a className="btn" href="/api/admin/export" download>
            ⬇ Histórico completo
          </a>
          <button className="btn btn-primary" onClick={() => setEditing("new")}>
            + Nuevo movimiento
          </button>
        </div>
      </div>

      <div className="card p-3 sm:p-4 space-y-3">
        <div className="flex flex-wrap items-center gap-2">
          {!allMonths && <MonthPicker month={month} onChange={setMonth} />}
          <label className="flex items-center gap-2 text-sm text-slate-300 ml-1">
            <input type="checkbox" checked={allMonths} onChange={(e) => setAllMonths(e.target.checked)} className="accent-emerald-500" />
            Todos los meses
          </label>
        </div>
        <div className="grid grid-cols-2 md:grid-cols-5 gap-2">
          <select className="input" value={type} onChange={(e) => setType(e.target.value)}>
            <option value="">Todos los tipos</option>
            <option value="EXPENSE">Gastos</option>
            <option value="INCOME">Ingresos</option>
            <option value="TRANSFER">Entre mis cuentas</option>
          </select>
          <select className="input" value={bank} onChange={(e) => setBank(e.target.value)}>
            <option value="">Todos los bancos</option>
            {BANKS.map((b) => (
              <option key={b.code} value={b.code}>
                {b.name}
              </option>
            ))}
          </select>
          <select className="input" value={categoryId} onChange={(e) => setCategoryId(e.target.value)}>
            <option value="">Todas las categorías</option>
            <option value="none">Sin categoría</option>
            {cats.map((c) => (
              <option key={c.id} value={c.id}>
                {c.icon} {c.name}
              </option>
            ))}
          </select>
          <select className="input" value={status} onChange={(e) => setStatus(e.target.value)}>
            <option value="">Todos los estados</option>
            <option value="CONFIRMED">Confirmados</option>
            <option value="PENDING">Por revisar</option>
            <option value="SKIPPED">Omitidos</option>
          </select>
          <input className="input col-span-2 md:col-span-1" placeholder="Buscar comercio o nota…" value={q} onChange={(e) => setQ(e.target.value)} />
        </div>
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm">
          <span className="text-slate-400">{txs ? `${txs.length} movimiento${txs.length === 1 ? "" : "s"}` : "…"}</span>
          <span className="text-emerald-300 tabular-nums">+{money(totals.inc)}</span>
          <span className="text-rose-300 tabular-nums">-{money(totals.exp)}</span>
          {filtersOn && (
            <button
              className="text-xs text-slate-400 underline ml-auto"
              onClick={() => {
                setType("");
                setBank("");
                setCategoryId("");
                setStatus("");
                setQ("");
              }}
            >
              Limpiar filtros
            </button>
          )}
        </div>
      </div>

      <ErrorBox msg={error} />
      {!txs ? (
        !error && <Loading />
      ) : txs.length === 0 ? (
        <div className="card">
          <EmptyState title="No hay movimientos con estos filtros">Registra uno con “+ Nuevo movimiento”.</EmptyState>
        </div>
      ) : (
        <div className="space-y-3">
          {groups.map((g) => (
            <section key={g.day} className="card overflow-hidden">
              <div className="flex items-center justify-between px-4 py-2 bg-white/[0.03] border-b border-white/5 text-xs">
                <span className="font-medium text-slate-300 capitalize">{dayTitle(g.day)}</span>
                <span className={`tabular-nums ${g.net >= 0 ? "text-emerald-400" : "text-rose-400"}`}>
                  {g.net >= 0 ? "+" : ""}
                  {money(g.net)}
                </span>
              </div>
              <ul className="divide-y divide-white/5">
                {g.items.map((t) => (
                  <TxRow key={t.id} t={t} cats={cats} concepts={concepts} onClick={() => setEditing(t)} />
                ))}
              </ul>
            </section>
          ))}
          {txs.length >= 2000 && <p className="text-xs text-slate-500 text-center">Mostrando los 2.000 más recientes. Usa filtros para ver más.</p>}
        </div>
      )}

      {editing && (
        <TxModal
          tx={editing === "new" ? null : editing}
          cats={cats}
          concepts={concepts}
          onClose={() => setEditing(null)}
          onSaved={() => {
            setEditing(null);
            setReload((r) => r + 1);
            onChanged();
          }}
        />
      )}
    </div>
  );
}

function TxRow({
  t,
  cats,
  concepts,
  onClick,
}: {
  t: Transaction;
  cats: TabProps["cats"];
  concepts: TabProps["concepts"];
  onClick: () => void;
}) {
  const { cat, concept } = categoryOf(t, cats, concepts);
  const sign = t.type === "EXPENSE" ? "-" : t.type === "INCOME" ? "+" : "";
  const color = t.type === "EXPENSE" ? "text-rose-300" : t.type === "INCOME" ? "text-emerald-300" : "text-indigo-300";
  return (
    <li>
      <button onClick={onClick} className="w-full flex items-center gap-3 px-4 py-2.5 text-left hover:bg-white/[0.03]">
        <span
          className="w-9 h-9 shrink-0 rounded-xl flex items-center justify-center text-lg"
          style={{ background: (cat?.color ?? "#64748b") + "26" }}
        >
          {cat?.icon ?? "❔"}
        </span>
        <div className="min-w-0 flex-1">
          <p className="truncate text-sm font-medium">{t.note || concept?.name || t.merchant || cat?.name || TYPE_LABEL[t.type]}</p>
          <p className="text-xs text-slate-500 flex flex-wrap items-center gap-x-2 gap-y-0.5">
            <span>{localDateTime(t.occurredAt).slice(11)}</span>
            <span className="truncate">
              {cat ? cat.name : "Sin categoría"}
              {concept && <span className="text-slate-400"> · {concept.name}</span>}
            </span>
            {t.merchant && (t.note || concept) && <span className="truncate text-slate-400">{t.merchant}</span>}
            <BankBadge bank={t.bank} />
            {t.status !== "CONFIRMED" && (
              <span className={`chip ${t.status === "PENDING" ? "border-amber-400/40 text-amber-300" : "border-slate-500/40 text-slate-400"}`}>
                {STATUS_LABEL[t.status]}
              </span>
            )}
          </p>
        </div>
        <span className={`tabular-nums font-semibold whitespace-nowrap ${color} ${t.status === "SKIPPED" ? "line-through opacity-50" : ""}`}>
          {sign}
          {money(t.amount)}
        </span>
      </button>
    </li>
  );
}
