// Editor de movimiento: monto, tipo, sugerencias del historial, categoría, concepto libre, banco, comercio, nota y fecha.
import { useEffect, useMemo, useState } from "react";
import { db, useLive } from "../core/db";
import { BANKS, COLORS, OWN_TRANSFER } from "../core/defaults";
import { dateTime, fromLocalInput, moneyRaw, parseInput, toLocalInput } from "../core/fmt";
import { norm } from "../core/parser";
import { noteKey, type Prediction } from "../core/predictor";
import * as repo from "../core/repo";
import type { Transaction, TxType } from "../core/types";
import { Pill } from "./components";
import { useApp } from "./store";
import MoneyInput from "./MoneyInput";


export default function TxEditor({ tx, isNew, onDone }: { tx: Transaction; isNew: boolean; onDone: (msg?: string) => void }) {
  const { categories, concepts } = useApp();
  const [d, setD] = useState<Transaction>(tx);
  const [amount, setAmount] = useState(tx.amount);
  const [conceptText, setConceptText] = useState(concepts.find((c) => c.id === tx.conceptId)?.name ?? "");
  const [preds, setPreds] = useState<Prediction[]>([]);
  const [newCat, setNewCat] = useState<string | null>(null);
  const [showRaw, setShowRaw] = useState(false);
  const [saving, setSaving] = useState(false);
  const [confirmDel, setConfirmDel] = useState(false);

  // Autocompletar: notas y comercios usados antes.
  const history = useLive(() => db.transactions.filter((t) => !t.deleted && t.status === "CONFIRMED").toArray(), [], [] as Transaction[]);
  const notes = useMemo(() => [...new Set(history.filter((t) => t.note).sort((a, b) => Number(b.categoryId === d.categoryId) - Number(a.categoryId === d.categoryId)).map((t) => t.note!.trim()))].slice(0, 200), [history, d.categoryId]);
  const merchants = useMemo(() => [...new Set(history.filter((t) => t.merchant).map((t) => t.merchant!))].slice(0, 200), [history]);

  // Sugerencias por llave/cuenta, comercio o valor (se recalculan al escribir).
  useEffect(() => {
    const h = setTimeout(async () => setPreds(await repo.predictFor({ ...d, amount })), 250);
    return () => clearTimeout(h);
  }, [d.merchant, amount, d.bank]); // eslint-disable-line react-hooks/exhaustive-deps

  const kindCats = categories.filter((c) => c.kind === d.type && !c.archived);
  const cat = categories.find((c) => c.id === d.categoryId);
  const catConcepts = concepts.filter((c) => c.categoryId === d.categoryId);
  const color = d.type === "INCOME" ? "var(--income)" : d.type === "TRANSFER" ? "var(--transfer)" : "var(--expense)";

  function setType(t: TxType) {
    if (t === d.type) return;
    const keep = categories.some((c) => c.id === d.categoryId && c.kind === t);
    setD({ ...d, type: t, categoryId: t === "TRANSFER" ? OWN_TRANSFER : keep ? d.categoryId : null, conceptId: null });
    setConceptText("");
  }

  async function saveTx() {
    setSaving(true);
    const name = conceptText.trim();
    let conceptId: string | null = null;
    if (name && d.categoryId) {
      conceptId = catConcepts.find((c) => norm(c.name) === norm(name))?.id ?? (await repo.saveConcept(d.categoryId, name)).id;
    }
    await repo.save({ ...d, amount, conceptId, status: "CONFIRMED" });
    onDone(isNew ? "Movimiento registrado ✔" : "Guardado ✔");
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
      <div className="row">
        <h2 className="grow" style={{ margin: 0, fontSize: "1.2rem" }}>
          {isNew ? "Nuevo movimiento" : tx.status === "PENDING" ? "¿Registrar este movimiento?" : "Editar movimiento"}
        </h2>
        <button className="btn-text" onClick={() => onDone()}>✕</button>
      </div>

      <div className="row" style={{ border: "1px solid var(--border)", borderRadius: 16, padding: "6px 14px" }}>
        <span style={{ fontSize: 26, color }}>$</span>
        <MoneyInput
          className="grow" placeholder="0" value={amount} autoFocus={isNew} onChange={setAmount}
          style={{ border: "none", outline: "none", background: "none", fontSize: 32, fontWeight: 800, color }}
        />
      </div>

      {preds.length > 0 && (
        <div>
          <div className="muted" style={{ marginBottom: 4 }}>✨ Sugerencias de tu historial</div>
          {preds.map((p, i) => {
            const c = categories.find((x) => x.id === p.categoryId);
            if (!c) return null;
            const k = concepts.find((x) => x.id === p.conceptId);
            const applied = d.categoryId === p.categoryId && d.conceptId === p.conceptId && noteKey(d.note) === noteKey(p.note);
            return (
              <div key={i} className="txrow" style={{ background: applied ? c.color + "2e" : "var(--surface-2)", marginBottom: 4 }}
                onClick={() => { setD({ ...d, type: p.type, categoryId: p.categoryId, conceptId: p.conceptId, note: p.note }); setConceptText(k?.name ?? ""); }}>
                <span style={{ fontSize: 20 }}>{c.icon}</span>
                <div className="grow">
                  <div style={{ fontWeight: 600 }}>{c.name}{k ? ` › ${k.name}` : ""}{p.note ? ` · "${p.note}"` : ""}</div>
                  <div className="muted">{p.reason}</div>
                </div>
                {applied && <span style={{ color: c.color, fontWeight: 800 }}>✓</span>}
              </div>
            );
          })}
        </div>
      )}

      <div className="wrap">
        {(["EXPENSE", "INCOME", "TRANSFER"] as TxType[]).map((t) => (
          <Pill key={t} on={d.type === t} onClick={() => setType(t)}>{t === "EXPENSE" ? "Gasto" : t === "INCOME" ? "Ingreso" : "Entre cuentas"}</Pill>
        ))}
      </div>

      <div>
        <div className="muted" style={{ marginBottom: 6 }}>Categoría</div>
        <div className="wrap">
          {kindCats.map((c) => (
            <Pill key={c.id} on={d.categoryId === c.id} color={c.color}
              onClick={() => { if (d.categoryId !== c.id) setConceptText(""); setD({ ...d, categoryId: c.id, conceptId: d.categoryId === c.id ? d.conceptId : null }); }}>
              {c.icon} {c.name}
            </Pill>
          ))}
          {newCat === null && <Pill onClick={() => setNewCat("")}>＋ Nueva</Pill>}
        </div>
        {newCat !== null && (
          <div className="row" style={{ marginTop: 6 }}>
            <input className="input grow" autoFocus placeholder="Nombre de la categoría" value={newCat} onChange={(e) => setNewCat(e.target.value.slice(0, 60))} />
            <button className="btn" disabled={!newCat.trim()} onClick={async () => {
              const c = await repo.addCategory(newCat, "📦", d.type, COLORS[Math.floor(Math.random() * COLORS.length)]);
              setD({ ...d, categoryId: c.id, conceptId: null });
              setConceptText("");
              setNewCat(null);
            }}>Crear</button>
          </div>
        )}
      </div>

      {cat && (
        <div>
          <label className="field">Concepto (opcional)
            <input className="input" list="dl-concepts" placeholder="Ej: Almuerzo de trabajo, Gasolina…" value={conceptText} onChange={(e) => setConceptText(e.target.value.slice(0, 60))} />
          </label>
          <datalist id="dl-concepts">{catConcepts.map((c) => <option key={c.id} value={c.name} />)}</datalist>
          {catConcepts.length > 0 && (
            <div className="wrap" style={{ marginTop: 6 }}>
              {catConcepts.slice(0, 12).map((k) => {
                const on = norm(conceptText.trim()) === norm(k.name);
                return <Pill key={k.id} on={on} color={cat.color} onClick={() => setConceptText(on ? "" : k.name)}>{k.name}</Pill>;
              })}
            </div>
          )}
        </div>
      )}

      <div>
        <div className="muted" style={{ marginBottom: 6 }}>Banco / cuenta</div>
        <div className="wrap">
          {BANKS.map((b) => <Pill key={b.code} on={d.bank === b.code} color={b.code === "BANCOLOMBIA" || b.code === "LULO" ? "var(--transfer)" : b.color} onClick={() => setD({ ...d, bank: b.code })}>{b.name}</Pill>)}
        </div>
      </div>

      <label className="field">Comercio / persona
        <input className="input" list="dl-merchants" value={d.merchant ?? ""} onChange={(e) => setD({ ...d, merchant: e.target.value.slice(0, 120) || null })} />
      </label>
      <datalist id="dl-merchants">{merchants.map((m) => <option key={m} value={m} />)}</datalist>

      <label className="field">Nota
        <input className="input" list="dl-notes" value={d.note ?? ""} onChange={(e) => setD({ ...d, note: e.target.value.slice(0, 500) || null })} />
      </label>
      <datalist id="dl-notes">{notes.map((n) => <option key={n} value={n} />)}</datalist>

      <label className="field">Fecha y hora
        <input className="input" type="datetime-local" value={toLocalInput(d.occurredAt)} onChange={(e) => e.target.value && setD({ ...d, occurredAt: fromLocalInput(e.target.value) })} />
      </label>

      {d.raw && (
        <div>
          <button className="btn-text" onClick={() => setShowRaw(!showRaw)}>{showRaw ? "Ocultar mensaje original" : "Ver mensaje original"}</button>
          {showRaw && <div className="muted" style={{ whiteSpace: "pre-wrap" }}>{d.raw}</div>}
        </div>
      )}

      <div className="row" style={{ marginTop: 4 }}>
        {tx.status === "PENDING" && !isNew && <button className="btn grow" onClick={async () => { await repo.skip(tx.id); onDone("Omitido"); }}>Omitir</button>}
        {!isNew && tx.status !== "PENDING" && <button className="btn btn-danger grow" onClick={async () => { if (!confirmDel) return setConfirmDel(true); await repo.remove(tx.id); onDone("Movimiento eliminado"); }}>{confirmDel ? "¿Seguro?" : "Eliminar"}</button>}
        <button className="btn btn-primary grow" style={{ flexGrow: 1.5 }} disabled={amount <= 0 || !d.categoryId || saving} onClick={saveTx}>
          {isNew || tx.status === "PENDING" ? "Registrar" : "Guardar"}
        </button>
      </div>
      {!d.categoryId && <div className="muted" style={{ textAlign: "right" }}>Elige una categoría para registrar</div>}
      {!isNew && <div className="muted">{dateTime(tx.occurredAt)}</div>}
    </div>
  );
}
