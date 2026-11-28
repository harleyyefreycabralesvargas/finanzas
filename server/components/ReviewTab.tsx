"use client";

import { useEffect, useState } from "react";
import type { Transaction, TxType } from "@/lib/types";
import { TYPE_LABEL } from "@/lib/types";
import { api } from "@/lib/api";
import { localDateTime, money } from "@/lib/money";
import type { TabProps } from "./Dashboard";
import TxModal, { CategoryConceptPicker } from "./TxModal";
import { BankBadge, EmptyState, ErrorBox, Loading } from "./ui";

export default function ReviewTab({ cats, concepts, version, onChanged }: TabProps) {
  const [txs, setTxs] = useState<Transaction[] | null>(null);
  const [error, setError] = useState("");
  const [editing, setEditing] = useState<Transaction | null>(null);
  const [reload, setReload] = useState(0);

  useEffect(() => {
    let alive = true;
    setError("");
    api<{ transactions: Transaction[] }>("/api/admin/transactions?status=PENDING")
      .then((j) => alive && setTxs(j.transactions))
      .catch((e) => alive && setError((e as Error).message));
    return () => {
      alive = false;
    };
  }, [version, reload]);

  const done = (id: string) => {
    setTxs((list) => list?.filter((t) => t.id !== id) ?? null);
    onChanged();
  };

  return (
    <div className="space-y-4">
      <div>
        <h2 className="text-xl font-semibold">Por revisar</h2>
        <p className="text-sm text-slate-400 mt-1">
          Movimientos detectados automáticamente (notificaciones o SMS). Elige la categoría y regístralos, u omítelos si no son
          reales. Solo los registrados cuentan en tus totales.
        </p>
      </div>
      <ErrorBox msg={error} />
      {!txs ? (
        !error && <Loading />
      ) : txs.length === 0 ? (
        <div className="card">
          <EmptyState title="¡Todo al día! 🎉">No tienes movimientos pendientes por revisar.</EmptyState>
        </div>
      ) : (
        <div className="grid md:grid-cols-2 gap-3">
          {txs.map((t) => (
            <ReviewCard key={t.id} t={t} cats={cats} concepts={concepts} onDone={() => done(t.id)} onEdit={() => setEditing(t)} />
          ))}
        </div>
      )}
      {editing && (
        <TxModal
          tx={editing}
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

function ReviewCard({
  t,
  cats,
  concepts,
  onDone,
  onEdit,
}: {
  t: Transaction;
  cats: TabProps["cats"];
  concepts: TabProps["concepts"];
  onDone: () => void;
  onEdit: () => void;
}) {
  const [type, setType] = useState<TxType>(t.type);
  const [categoryId, setCategoryId] = useState<string | null>(t.categoryId);
  const [conceptId, setConceptId] = useState<string | null>(t.conceptId);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  const quick = cats.filter((c) => c.kind === type && !c.archived);

  async function save(status: "CONFIRMED" | "SKIPPED") {
    setBusy(true);
    setError("");
    try {
      await api(`/api/admin/transactions/${t.id}`, {
        method: "PATCH",
        body: status === "CONFIRMED" ? { status, type, categoryId, conceptId } : { status },
      });
      onDone();
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
    }
  }

  const color = type === "EXPENSE" ? "text-rose-300" : type === "INCOME" ? "text-emerald-300" : "text-indigo-300";

  return (
    <div className="card p-4 space-y-3">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className={`text-xl font-bold tabular-nums ${color}`}>{money(t.amount)}</p>
          <p className="text-xs text-slate-400 mt-0.5 flex flex-wrap items-center gap-2">
            {localDateTime(t.occurredAt)} <BankBadge bank={t.bank} />
            {t.merchant && <span className="text-slate-300 truncate">{t.merchant}</span>}
          </p>
        </div>
        <button className="btn !px-2.5 !py-1 text-xs" onClick={onEdit}>
          Editar
        </button>
      </div>
      {t.raw && (
        <p className="rounded-xl bg-white/5 border border-white/10 p-2.5 text-xs text-slate-300 whitespace-pre-wrap break-words">{t.raw}</p>
      )}
      <div className="flex gap-1">
        {(["EXPENSE", "INCOME", "TRANSFER"] as TxType[]).map((k) => (
          <button
            key={k}
            onClick={() => {
              if (k !== type) {
                setType(k);
                setCategoryId(null);
                setConceptId(null);
              }
            }}
            className={`rounded-lg px-2.5 py-1 text-xs font-medium border ${
              type === k ? "border-emerald-400/40 bg-emerald-500/15 text-emerald-200" : "border-white/10 text-slate-400 hover:bg-white/5"
            }`}
          >
            {TYPE_LABEL[k]}
          </button>
        ))}
      </div>
      <div className="flex flex-wrap gap-1.5">
        {quick.map((c) => (
          <button
            key={c.id}
            onClick={() => {
              setCategoryId(c.id);
              if (c.id !== categoryId) setConceptId(null);
            }}
            className={`rounded-full px-2.5 py-1 text-xs border transition-colors ${
              categoryId === c.id ? "text-white" : "border-white/10 text-slate-300 hover:bg-white/5"
            }`}
            style={categoryId === c.id ? { background: c.color + "40", borderColor: c.color } : undefined}
          >
            {c.icon} {c.name}
          </button>
        ))}
      </div>
      {categoryId && concepts.some((x) => x.categoryId === categoryId) && (
        <CategoryConceptPicker
          compact
          type={type}
          categoryId={categoryId}
          conceptId={conceptId}
          cats={cats}
          concepts={concepts}
          onChange={(c, co) => {
            setCategoryId(c);
            setConceptId(co);
          }}
        />
      )}
      <ErrorBox msg={error} />
      <div className="flex gap-2">
        <button className="btn btn-primary flex-1" disabled={busy} onClick={() => save("CONFIRMED")}>
          ✓ Registrar
        </button>
        <button className="btn" disabled={busy} onClick={() => save("SKIPPED")}>
          Omitir
        </button>
      </div>
    </div>
  );
}
