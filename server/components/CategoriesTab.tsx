"use client";

import { useRef, useState } from "react";
import type { Category, Concept, TxType } from "@/lib/types";
import { api } from "@/lib/api";
import { money } from "@/lib/money";
import type { TabProps } from "./Dashboard";
import { ErrorBox, Modal, MoneyInput } from "./ui";

const KINDS: { kind: TxType; title: string; hint: string }[] = [
  { kind: "EXPENSE", title: "Gastos", hint: "Ponle presupuesto mensual a las que quieras controlar." },
  { kind: "INCOME", title: "Ingresos", hint: "" },
  { kind: "TRANSFER", title: "Entre mis cuentas", hint: "No cuentan como gasto ni ingreso." },
];

const PALETTE = ["#22C55E", "#F97316", "#3B82F6", "#A855F7", "#EAB308", "#06B6D4", "#EF4444", "#EC4899", "#8B5CF6", "#14B8A6", "#0EA5E9", "#F59E0B", "#94A3B8", "#10B981"];

export default function CategoriesTab({ cats, concepts, reloadCats, onChanged }: TabProps) {
  const [editing, setEditing] = useState<Category | { kind: TxType } | null>(null);
  const [error, setError] = useState("");

  async function run(fn: () => Promise<unknown>) {
    setError("");
    try {
      await fn();
      await reloadCats();
      onChanged();
    } catch (e) {
      setError((e as Error).message);
    }
  }

  return (
    <div className="space-y-4">
      <div>
        <h2 className="text-xl font-semibold">Categorías</h2>
        <p className="text-sm text-slate-400 mt-1">
          Los cambios se sincronizan con la app. Los <b>conceptos</b> son subcategorías opcionales (p. ej. Comida → Almuerzo, Domicilio).
        </p>
      </div>
      <ErrorBox msg={error} />
      {KINDS.map(({ kind, title, hint }) => {
        const list = cats.filter((c) => c.kind === kind).sort((a, b) => Number(a.archived) - Number(b.archived) || a.sort - b.sort);
        const totalBudget = list.reduce((a, c) => a + (!c.archived && c.budget ? c.budget : 0), 0);
        return (
          <section key={kind} className="card p-4 sm:p-5">
            <div className="flex flex-wrap items-center justify-between gap-2 mb-3">
              <div>
                <h3 className="font-semibold">{title}</h3>
                {hint && <p className="text-xs text-slate-500">{hint}</p>}
              </div>
              <div className="flex items-center gap-3">
                {kind === "EXPENSE" && totalBudget > 0 && (
                  <span className="text-xs text-slate-400">Presupuesto total: {money(totalBudget)}</span>
                )}
                <button className="btn" onClick={() => setEditing({ kind })}>
                  + Agregar
                </button>
              </div>
            </div>
            <ul className="divide-y divide-white/5">
              {list.map((c) => (
                <CategoryRow
                  key={c.id}
                  c={c}
                  concepts={concepts.filter((x) => x.categoryId === c.id)}
                  onEdit={() => setEditing(c)}
                  run={run}
                />
              ))}
            </ul>
          </section>
        );
      })}
      {editing && (
        <CategoryModal
          initial={editing}
          onClose={() => setEditing(null)}
          onSaved={async () => {
            setEditing(null);
            await reloadCats();
            onChanged();
          }}
        />
      )}
    </div>
  );
}

function CategoryRow({
  c,
  concepts,
  onEdit,
  run,
}: {
  c: Category;
  concepts: Concept[];
  onEdit: () => void;
  run: (fn: () => Promise<unknown>) => Promise<void>;
}) {
  const [adding, setAdding] = useState(false);
  const [name, setName] = useState("");
  const busy = useRef(false);

  async function add() {
    if (busy.current) return;
    const n = name.trim();
    if (!n) return setAdding(false);
    busy.current = true;
    await run(() => api("/api/admin/concepts", { method: "POST", body: { categoryId: c.id, name: n } }));
    busy.current = false;
    setName("");
    setAdding(false);
  }

  return (
    <li className={`py-3 ${c.archived ? "opacity-50" : ""}`}>
      <div className="flex items-center gap-3">
        <span className="w-9 h-9 shrink-0 rounded-xl flex items-center justify-center text-lg" style={{ background: c.color + "2e" }}>
          {c.icon}
        </span>
        <div className="min-w-0 flex-1">
          <p className="font-medium truncate">
            {c.name}
            {c.archived && <span className="text-xs text-slate-400 font-normal"> · archivada</span>}
          </p>
          {c.kind === "EXPENSE" && (
            <p className="text-xs text-slate-500">{c.budget !== null ? `Presupuesto: ${money(c.budget)} / mes` : "Sin presupuesto"}</p>
          )}
        </div>
        <span className="w-3 h-3 rounded-full shrink-0" style={{ background: c.color }} />
        <button className="btn !px-2.5 !py-1 text-xs" onClick={onEdit}>
          Editar
        </button>
      </div>
      <div className="flex flex-wrap items-center gap-1.5 mt-2 ml-12">
        {concepts.map((x) => (
          <span key={x.id} className="chip border-white/10 text-slate-300 bg-white/5">
            <button
              title="Renombrar"
              onClick={() => {
                const n = prompt("Nuevo nombre del concepto", x.name)?.trim();
                if (n && n !== x.name) run(() => api(`/api/admin/concepts/${x.id}`, { method: "PATCH", body: { name: n } }));
              }}
            >
              {x.name}
            </button>
            <button
              title="Eliminar concepto"
              className="text-slate-500 hover:text-rose-300 ml-0.5"
              onClick={() => {
                if (confirm(`¿Eliminar el concepto “${x.name}”? Los movimientos que lo usan quedan sin concepto.`))
                  run(() => api(`/api/admin/concepts/${x.id}`, { method: "DELETE" }));
              }}
            >
              ✕
            </button>
          </span>
        ))}
        {adding ? (
          <form
            onSubmit={(e) => {
              e.preventDefault();
              add();
            }}
            className="flex items-center gap-1"
          >
            <input
              autoFocus
              className="input !py-1 !text-xs w-36"
              placeholder="Nuevo concepto"
              maxLength={60}
              value={name}
              onChange={(e) => setName(e.target.value)}
              onBlur={add}
            />
          </form>
        ) : (
          <button className="chip border-dashed border-white/20 text-slate-400 hover:text-slate-200" onClick={() => setAdding(true)}>
            + concepto
          </button>
        )}
      </div>
    </li>
  );
}

function CategoryModal({
  initial,
  onClose,
  onSaved,
}: {
  initial: Category | { kind: TxType };
  onClose: () => void;
  onSaved: () => void;
}) {
  const existing = "id" in initial ? initial : null;
  const [name, setName] = useState(existing?.name ?? "");
  const [icon, setIcon] = useState(existing?.icon ?? "📦");
  const [color, setColor] = useState(existing?.color ?? PALETTE[Math.floor(Math.random() * PALETTE.length)]);
  const [kind, setKind] = useState<TxType>(initial.kind);
  const [hasBudget, setHasBudget] = useState(existing?.budget != null);
  const [budget, setBudget] = useState(existing?.budget ?? 0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function save(extra?: Record<string, unknown>) {
    setBusy(true);
    setError("");
    const body = {
      name: name.trim(),
      icon: icon.trim() || "📦",
      color,
      kind,
      budget: kind === "EXPENSE" && hasBudget ? budget : null,
      ...extra,
    };
    try {
      if (existing) await api(`/api/admin/categories/${existing.id}`, { method: "PATCH", body });
      else await api("/api/admin/categories", { method: "POST", body });
      onSaved();
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
    }
  }

  async function remove() {
    if (!existing || !confirm(`¿Eliminar “${existing.name}”? Sus movimientos quedarán con la categoría eliminada (se verán como “Sin categoría”). Si solo quieres ocultarla, mejor archívala.`))
      return;
    setBusy(true);
    try {
      await api(`/api/admin/categories/${existing.id}`, { method: "DELETE" });
      onSaved();
    } catch (e) {
      setError((e as Error).message);
      setBusy(false);
    }
  }

  return (
    <Modal title={existing ? "Editar categoría" : "Nueva categoría"} onClose={onClose}>
      <div className="space-y-4">
        <div className="grid grid-cols-[5rem_1fr] gap-3">
          <div>
            <label className="label">Emoji</label>
            <input className="input text-center text-lg" value={icon} maxLength={8} onChange={(e) => setIcon(e.target.value)} />
          </div>
          <div>
            <label className="label">Nombre</label>
            <input className="input" value={name} maxLength={60} autoFocus={!existing} onChange={(e) => setName(e.target.value)} />
          </div>
        </div>
        <div>
          <label className="label">Color</label>
          <div className="flex flex-wrap items-center gap-2">
            {PALETTE.map((p) => (
              <button
                key={p}
                onClick={() => setColor(p)}
                className={`w-7 h-7 rounded-full ${color.toLowerCase() === p.toLowerCase() ? "ring-2 ring-white ring-offset-2 ring-offset-slate-900" : ""}`}
                style={{ background: p }}
                title={p}
              />
            ))}
            <input type="color" className="w-9 h-8 rounded bg-transparent" value={color} onChange={(e) => setColor(e.target.value.toUpperCase())} />
          </div>
        </div>
        <div>
          <label className="label">Tipo</label>
          <select className="input" value={kind} onChange={(e) => setKind(e.target.value as TxType)}>
            <option value="EXPENSE">Gasto</option>
            <option value="INCOME">Ingreso</option>
            <option value="TRANSFER">Entre mis cuentas</option>
          </select>
        </div>
        {kind === "EXPENSE" && (
          <div className="space-y-2">
            <label className="flex items-center gap-2 text-sm">
              <input type="checkbox" className="accent-emerald-500" checked={hasBudget} onChange={(e) => setHasBudget(e.target.checked)} />
              Presupuesto mensual
            </label>
            {hasBudget && <MoneyInput value={budget} onChange={setBudget} />}
          </div>
        )}
        <ErrorBox msg={error} />
        <div className="flex flex-wrap items-center gap-2 pt-1">
          {existing && (
            <>
              <button className="btn btn-danger" onClick={remove} disabled={busy}>
                Eliminar
              </button>
              <button className="btn" onClick={() => save({ archived: !existing.archived })} disabled={busy || !name.trim()}>
                {existing.archived ? "Restaurar" : "Archivar"}
              </button>
            </>
          )}
          <div className="ml-auto flex gap-2">
            <button className="btn" onClick={onClose} disabled={busy}>
              Cancelar
            </button>
            <button className="btn btn-primary" onClick={() => save()} disabled={busy || !name.trim()}>
              {busy ? "Guardando…" : "Guardar"}
            </button>
          </div>
        </div>
      </div>
    </Modal>
  );
}
