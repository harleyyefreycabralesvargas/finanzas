"use client";

import { useState } from "react";
import type { Category, Concept, Transaction, TxStatus, TxType } from "@/lib/types";
import { BANKS, TYPE_LABEL } from "@/lib/types";
import { api } from "@/lib/api";
import { fromLocalInput, toLocalInput } from "@/lib/money";
import { ErrorBox, Modal, MoneyInput } from "./ui";

export function categoryOf(t: Pick<Transaction, "categoryId" | "conceptId">, cats: Category[], concepts: Concept[]) {
  const c = t.categoryId ? cats.find((x) => x.id === t.categoryId) : undefined;
  const co = t.conceptId ? concepts.find((x) => x.id === t.conceptId) : undefined;
  return { cat: c, concept: co };
}

/** Selector de categoría (filtrada por tipo) + concepto opcional (filtrado por categoría). */
export function CategoryConceptPicker({
  type,
  categoryId,
  conceptId,
  cats,
  concepts,
  onChange,
  compact,
}: {
  type: TxType;
  categoryId: string | null;
  conceptId: string | null;
  cats: Category[];
  concepts: Concept[];
  onChange: (categoryId: string | null, conceptId: string | null) => void;
  compact?: boolean;
}) {
  const options = cats.filter((c) => (c.kind === type && !c.archived) || c.id === categoryId);
  const cons = categoryId ? concepts.filter((x) => x.categoryId === categoryId) : [];
  return (
    <div className={compact ? "flex flex-wrap gap-2" : "grid sm:grid-cols-2 gap-3"}>
      <div className={compact ? "min-w-[12rem] flex-1" : ""}>
        {!compact && <label className="label">Categoría</label>}
        <select className="input" value={categoryId ?? ""} onChange={(e) => onChange(e.target.value || null, null)}>
          <option value="">Sin categoría</option>
          {options.map((c) => (
            <option key={c.id} value={c.id}>
              {c.icon} {c.name}
              {c.archived ? " (archivada)" : ""}
            </option>
          ))}
        </select>
      </div>
      {(!compact || cons.length > 0) && (
        <div className={compact ? "min-w-[10rem] flex-1" : ""}>
          {!compact && <label className="label">Concepto (opcional)</label>}
          <select
            className="input"
            value={conceptId ?? ""}
            disabled={!cons.length}
            onChange={(e) => onChange(categoryId, e.target.value || null)}
          >
            <option value="">{cons.length ? "Sin concepto" : categoryId ? "Esta categoría no tiene conceptos" : "Elige una categoría"}</option>
            {cons.map((x) => (
              <option key={x.id} value={x.id}>
                {x.name}
              </option>
            ))}
          </select>
        </div>
      )}
    </div>
  );
}

const STATUS_LABEL: Record<TxStatus, string> = { CONFIRMED: "Confirmado", PENDING: "Por revisar", SKIPPED: "Omitido" };

export default function TxModal({
  tx,
  cats,
  concepts,
  onClose,
  onSaved,
}: {
  tx: Transaction | null;
  cats: Category[];
  concepts: Concept[];
  onClose: () => void;
  onSaved: () => void;
}) {
  const [amount, setAmount] = useState(tx?.amount ?? 0);
  const [type, setType] = useState<TxType>(tx?.type ?? "EXPENSE");
  const [bank, setBank] = useState(tx?.bank ?? "EFECTIVO");
  const [categoryId, setCategoryId] = useState<string | null>(tx?.categoryId ?? null);
  const [conceptId, setConceptId] = useState<string | null>(tx?.conceptId ?? null);
  const [merchant, setMerchant] = useState(tx?.merchant ?? "");
  const [note, setNote] = useState(tx?.note ?? "");
  const [when, setWhen] = useState(toLocalInput(tx?.occurredAt ?? Date.now()));
  const [status, setStatus] = useState<TxStatus>(tx?.status ?? "CONFIRMED");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function save() {
    if (!when) return setError("Indica la fecha y hora");
    setBusy(true);
    setError("");
    const body = {
      amount,
      type,
      bank,
      categoryId,
      conceptId,
      merchant: merchant.trim() || null,
      note: note.trim() || null,
      occurredAt: fromLocalInput(when),
      status,
    };
    try {
      if (tx) await api(`/api/admin/transactions/${tx.id}`, { method: "PATCH", body });
      else await api("/api/admin/transactions", { method: "POST", body });
      onSaved();
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
    }
  }

  async function remove() {
    if (!tx || !confirm("¿Eliminar este movimiento? También se borrará en la app.")) return;
    setBusy(true);
    try {
      await api(`/api/admin/transactions/${tx.id}`, { method: "DELETE" });
      onSaved();
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
    }
  }

  return (
    <Modal title={tx ? "Editar movimiento" : "Nuevo movimiento"} onClose={onClose}>
      <div className="space-y-4">
        {tx?.raw && (
          <div className="rounded-xl bg-white/5 border border-white/10 p-3 text-xs text-slate-300 whitespace-pre-wrap break-words">
            <p className="label !mb-1">Texto original</p>
            {tx.raw}
          </div>
        )}
        <div className="grid grid-cols-3 gap-1 rounded-xl bg-white/5 p-1">
          {(["EXPENSE", "INCOME", "TRANSFER"] as TxType[]).map((t) => (
            <button
              key={t}
              type="button"
              onClick={() => {
                if (t !== type) {
                  setType(t);
                  setCategoryId(null);
                  setConceptId(null);
                }
              }}
              className={`rounded-lg py-1.5 text-sm font-medium ${
                type === t
                  ? t === "EXPENSE"
                    ? "bg-rose-500/20 text-rose-200"
                    : t === "INCOME"
                      ? "bg-emerald-500/20 text-emerald-200"
                      : "bg-indigo-500/20 text-indigo-200"
                  : "text-slate-400 hover:bg-white/5"
              }`}
            >
              {TYPE_LABEL[t]}
            </button>
          ))}
        </div>
        <div className="grid sm:grid-cols-2 gap-3">
          <div>
            <label className="label">Monto</label>
            <MoneyInput value={amount} onChange={setAmount} autoFocus={!tx} />
          </div>
          <div>
            <label className="label">Banco / cuenta</label>
            <select className="input" value={bank} onChange={(e) => setBank(e.target.value)}>
              {BANKS.map((b) => (
                <option key={b.code} value={b.code}>
                  {b.name}
                </option>
              ))}
              {!BANKS.some((b) => b.code === bank) && <option value={bank}>{bank}</option>}
            </select>
          </div>
        </div>
        <CategoryConceptPicker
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
        <div className="grid sm:grid-cols-2 gap-3">
          <div>
            <label className="label">Comercio / persona</label>
            <input className="input" value={merchant} maxLength={120} onChange={(e) => setMerchant(e.target.value)} placeholder="Ej. Éxito, Juan" />
          </div>
          <div>
            <label className="label">Fecha y hora (Colombia)</label>
            <input className="input" type="datetime-local" value={when} onChange={(e) => setWhen(e.target.value)} />
          </div>
        </div>
        <div>
          <label className="label">Nota</label>
          <input className="input" value={note} maxLength={500} onChange={(e) => setNote(e.target.value)} placeholder="Opcional" />
        </div>
        {tx && (
          <div>
            <label className="label">Estado</label>
            <select className="input" value={status} onChange={(e) => setStatus(e.target.value as TxStatus)}>
              {(Object.keys(STATUS_LABEL) as TxStatus[]).map((s) => (
                <option key={s} value={s}>
                  {STATUS_LABEL[s]}
                </option>
              ))}
            </select>
          </div>
        )}
        <ErrorBox msg={error} />
        <div className="flex items-center gap-2 pt-1">
          {tx && (
            <button className="btn btn-danger" onClick={remove} disabled={busy}>
              Eliminar
            </button>
          )}
          <div className="ml-auto flex gap-2">
            <button className="btn" onClick={onClose} disabled={busy}>
              Cancelar
            </button>
            <button className="btn btn-primary" onClick={save} disabled={busy || amount <= 0}>
              {busy ? "Guardando…" : "Guardar"}
            </button>
          </div>
        </div>
      </div>
    </Modal>
  );
}

export { STATUS_LABEL };
