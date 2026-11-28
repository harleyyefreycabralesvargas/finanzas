// Categorías y conceptos: filtro por tipo, presupuesto mensual del mes en curso y editores.
import { useState } from "react";
import { COLORS, ICONS, OWN_TRANSFER } from "../core/defaults";
import { money, moneyRaw, parseInput } from "../core/fmt";
import * as repo from "../core/repo";
import type { Category, TxType } from "../core/types";
import { Badge, BudgetBar, Card, Pill, Sheet } from "../ui/components";
import { useApp } from "../ui/store";
import MoneyInput from "../ui/MoneyInput";

type Edit =
  | { what: "category"; cat: Category | null; kind: TxType }
  | { what: "concept"; categoryId: string; id?: string; name: string };

const fmtInput = (n: number) => (n > 0 ? moneyRaw(n).slice(1) : "");

export default function CategoriesScreen() {
  const { categories, concepts, monthTx, toast } = useApp();
  const [kind, setKind] = useState<TxType>("EXPENSE");
  const [edit, setEdit] = useState<Edit | null>(null);

  const list = categories.filter((c) => c.kind === kind);
  const spent = (id: string) =>
    monthTx.filter((t) => t.status === "CONFIRMED" && t.categoryId === id).reduce((s, t) => s + t.amount, 0);

  function close(msg?: string) {
    setEdit(null);
    if (msg) toast(msg);
  }

  return (
    <div className="screen">
      <h1 className="title">Categorías</h1>
      <div className="muted">
        Toca una categoría para editarla o ponerle presupuesto mensual. Los conceptos te dejan detallar más
        (ej: Comida › "Almuerzo").
      </div>

      <div className="wrap">
        <Pill on={kind === "EXPENSE"} onClick={() => setKind("EXPENSE")}>Gastos</Pill>
        <Pill on={kind === "INCOME"} onClick={() => setKind("INCOME")}>Ingresos</Pill>
        <Pill on={kind === "TRANSFER"} onClick={() => setKind("TRANSFER")}>Entre cuentas</Pill>
      </div>

      {list.map((cat) => {
        const s = spent(cat.id);
        const catConcepts = concepts.filter((k) => k.categoryId === cat.id);
        return (
          <Card key={cat.id}>
            <div className="txrow" onClick={() => setEdit({ what: "category", cat, kind })}>
              <Badge icon={cat.icon} color={cat.color} />
              <div className="grow">
                <div className="ellipsis" style={{ fontWeight: 600 }}>{cat.name}</div>
                <div className="muted ellipsis">
                  {cat.budget ? `${money(s)} de ${money(cat.budget)}`
                    : s > 0 ? `${money(s)} este mes`
                    : "Sin movimientos este mes"}
                </div>
              </div>
              <span style={{ color: "var(--accent)", fontWeight: 600 }}>Editar</span>
            </div>

            {!!cat.budget && <div style={{ marginTop: 6 }}><BudgetBar spent={s} budget={cat.budget} color={cat.color} /></div>}

            <div className="wrap" style={{ marginTop: 8 }}>
              {catConcepts.map((k) => (
                <Pill key={k.id} color={cat.color} onClick={() => setEdit({ what: "concept", categoryId: cat.id, id: k.id, name: k.name })}>
                  {k.name}
                </Pill>
              ))}
              <Pill onClick={() => setEdit({ what: "concept", categoryId: cat.id, name: "" })}>＋ Concepto</Pill>
            </div>
          </Card>
        );
      })}

      <button className="btn" onClick={() => setEdit({ what: "category", cat: null, kind })}>＋ Nueva categoría</button>

      {edit && edit.what === "category" && (
        <Sheet onClose={() => close()}>
          <CategoryEditor edit={edit} onClose={close} />
        </Sheet>
      )}
      {edit && edit.what === "concept" && (
        <Sheet onClose={() => close()}>
          <ConceptEditor edit={edit} onClose={close} />
        </Sheet>
      )}
    </div>
  );
}

function CategoryEditor({ edit, onClose }: { edit: { cat: Category | null; kind: TxType }; onClose: (msg?: string) => void }) {
  const { cat, kind } = edit;
  const catKind = cat?.kind ?? kind;
  const [name, setName] = useState(cat?.name ?? "");
  const [icon, setIcon] = useState(cat?.icon ?? "📦");
  const [color, setColor] = useState(cat?.color ?? COLORS[0]);
  const [budgetValue, setBudgetValue] = useState(cat?.budget ?? 0);
  const [confirmDel, setConfirmDel] = useState(false);
  const [saving, setSaving] = useState(false);
  const budget = catKind === "EXPENSE" && budgetValue > 0 ? budgetValue : null;

  async function saveCat() {
    setSaving(true);
    const n = name.trim();
    if (cat) await repo.saveCategory({ ...cat, name: n, icon, color, budget });
    else await repo.saveCategory({ id: crypto.randomUUID(), name: n, icon, color, kind: catKind, budget, sort: 0, archived: false, deleted: false, updatedAt: 0 });
    onClose("Guardado ✔");
  }

  async function delCat() {
    if (!cat) return;
    if (!confirmDel) { setConfirmDel(true); return; }
    await repo.deleteCategory(cat.id);
    onClose("Eliminado");
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
      <div className="row">
        <h2 className="grow" style={{ margin: 0, fontSize: "1.2rem" }}>{cat ? "Editar categoría" : "Nueva categoría"}</h2>
        <button className="btn-text" onClick={() => onClose()}>✕</button>
      </div>

      <label className="field">Nombre
        <input className="input" autoFocus value={name} placeholder="Ej: Comida" onChange={(e) => setName(e.target.value.slice(0, 60))} />
      </label>

      {catKind === "EXPENSE" && (
        <label className="field">Presupuesto mensual (opcional)
          <div className="row" style={{ border: "1px solid var(--border)", borderRadius: 12, padding: "2px 12px" }}>
            <span style={{ color: "var(--muted)" }}>$</span>
            <MoneyInput
              className="grow" placeholder="0" value={budgetValue} onChange={setBudgetValue}
              style={{ border: "none", outline: "none", background: "none", padding: "10px 0", fontSize: "1.05rem", fontWeight: 600 }}
            />
          </div>
        </label>
      )}

      <div>
        <div className="muted" style={{ marginBottom: 6 }}>Icono</div>
        <div className="wrap">
          {ICONS.map((i) => (
            <button key={i} onClick={() => setIcon(i)} aria-label={`Icono ${i}`}
              style={{
                width: 40, height: 40, borderRadius: 20, fontSize: "1.2rem", cursor: "pointer",
                background: icon === i ? color + "40" : "var(--surface)",
                border: "1px solid " + (icon === i ? color : "var(--border)"),
              }}>{i}</button>
          ))}
        </div>
      </div>

      <div>
        <div className="muted" style={{ marginBottom: 6 }}>Color</div>
        <div className="wrap">
          {COLORS.map((c) => (
            <button key={c} onClick={() => setColor(c)} aria-label={`Color ${c}`}
              style={{
                width: 30, height: 30, borderRadius: 15, background: c, cursor: "pointer",
                border: "3px solid " + (color === c ? "var(--text)" : "transparent"),
              }} />
          ))}
        </div>
      </div>

      <div className="row">
        {cat && cat.id !== OWN_TRANSFER && (
          <button className="btn btn-danger grow" onClick={delCat}>{confirmDel ? "¿Seguro?" : "Eliminar"}</button>
        )}
        <button className="btn grow" onClick={() => onClose()}>Cancelar</button>
        <button className="btn btn-primary grow" disabled={!name.trim() || saving} onClick={saveCat}>Guardar</button>
      </div>
    </div>
  );
}

function ConceptEditor({ edit, onClose }: { edit: { categoryId: string; id?: string; name: string }; onClose: (msg?: string) => void }) {
  const id = edit.id;
  const [name, setName] = useState(edit.name);
  const [saving, setSaving] = useState(false);

  async function saveConcept() {
    setSaving(true);
    await repo.saveConcept(edit.categoryId, name, id);
    onClose("Guardado ✔");
  }

  return (
    <div style={{ display: "flex", flexDirection: "column", gap: 12 }}>
      <div className="row">
        <h2 className="grow" style={{ margin: 0, fontSize: "1.2rem" }}>{edit.id ? "Editar concepto" : "Nuevo concepto"}</h2>
        <button className="btn-text" onClick={() => onClose()}>✕</button>
      </div>

      <label className="field">Nombre
        <input className="input" autoFocus placeholder="Ej: Almuerzo" value={name} onChange={(e) => setName(e.target.value.slice(0, 60))} />
      </label>

      <div className="row">
        {id && <button className="btn btn-danger grow" onClick={async () => { await repo.deleteConcept(id); onClose("Eliminado"); }}>Eliminar</button>}
        <button className="btn grow" onClick={() => onClose()}>Cancelar</button>
        <button className="btn btn-primary grow" disabled={!name.trim() || saving} onClick={saveConcept}>Guardar</button>
      </div>
    </div>
  );
}