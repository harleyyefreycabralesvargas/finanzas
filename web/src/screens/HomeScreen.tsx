// Inicio: resumen del mes, avisos por revisar, gastos por categoría, por banco y últimos movimientos.
import { useMemo } from "react";
import { bankColor, bankName } from "../core/defaults";
import { currentMonth, money, monthLabel, sameMonth, shiftMonth } from "../core/fmt";
import type { Category } from "../core/types";
import { Badge, Bar, BudgetBar, Card, Empty, MonthHeader, TxRow } from "../ui/components";
import { byId, useApp } from "../ui/store";

const pct = (r: number) => `${Math.round(r * 100)} %`;

interface CatRow {
  id: string;
  cat?: Category;
  total: number;
  count: number;
  budget: number;
  concepts: { name: string; total: number }[];
}

export default function HomeScreen() {
  const { month, setMonth, monthTx, pending, categories, concepts, ui, setUi, openTx, go } = useApp();
  const canNext = !sameMonth(month, currentMonth());
  const catMap = useMemo(() => byId(categories), [categories]);
  const conMap = useMemo(() => byId(concepts), [concepts]);

  // Solo los confirmados; los traspasos entre cuentas no son gasto ni ingreso.
  const sum = useMemo(() => {
    let expenses = 0;
    let incomes = 0;
    for (const t of monthTx) {
      if (t.status !== "CONFIRMED" || t.type === "TRANSFER") continue;
      if (t.type === "EXPENSE") expenses += t.amount;
      else incomes += t.amount;
    }
    return { expenses, incomes, balance: incomes - expenses };
  }, [monthTx]);

  const budget = useMemo(
    () => categories.filter((c) => c.kind === "EXPENSE" && (c.budget ?? 0) > 0).reduce((a, c) => a + (c.budget ?? 0), 0),
    [categories],
  );

  const catRows = useMemo(() => {
    const map = new Map<string, { total: number; count: number; cons: Map<string, number> }>();
    const touch = (id: string) => {
      let r = map.get(id);
      if (!r) { r = { total: 0, count: 0, cons: new Map() }; map.set(id, r); }
      return r;
    };
    for (const t of monthTx) {
      if (t.status !== "CONFIRMED" || t.type !== "EXPENSE") continue;
      const r = touch(t.categoryId ?? "");
      r.total += t.amount;
      r.count += 1;
      if (t.conceptId) r.cons.set(t.conceptId, (r.cons.get(t.conceptId) ?? 0) + t.amount);
    }
    // Las categorías con presupuesto siempre se muestran, aunque este mes no tengan nada.
    for (const c of categories) if (c.kind === "EXPENSE" && (c.budget ?? 0) > 0) touch(c.id);
    return [...map.entries()]
      .map(([id, r]): CatRow => ({
        id,
        cat: catMap.get(id),
        total: r.total,
        count: r.count,
        budget: catMap.get(id)?.budget ?? 0,
        concepts: [...r.cons.entries()]
          .map(([cid, total]) => ({ name: conMap.get(cid)?.name ?? "", total }))
          .filter((k) => k.name)
          .sort((a, b) => b.total - a.total),
      }))
      .sort((a, b) => b.total - a.total || (a.cat?.name ?? "").localeCompare(b.cat?.name ?? ""));
  }, [monthTx, categories, catMap, conMap]);
  const maxCat = Math.max(0, ...catRows.map((r) => r.total));

  const bankRows = useMemo(() => {
    const map = new Map<string, { incomes: number; expenses: number }>();
    for (const t of monthTx) {
      if (t.status !== "CONFIRMED" || t.type === "TRANSFER") continue;
      const r = map.get(t.bank) ?? { incomes: 0, expenses: 0 };
      if (t.type === "INCOME") r.incomes += t.amount;
      else r.expenses += t.amount;
      map.set(t.bank, r);
    }
    return [...map.entries()].map(([code, r]) => ({ code, ...r })).sort((a, b) => b.expenses - a.expenses);
  }, [monthTx]);

  const recent = useMemo(() => monthTx.slice(0, 8), [monthTx]);

  const summary = (
    <div className="hero">
      <div className="row">
        <div className="grow">
          <div style={{ opacity: 0.85, fontSize: "0.85rem" }}>Gastos del mes</div>
          <div className="big">{money(sum.expenses)}</div>
        </div>
        <button
          className="btn"
          style={{ background: "transparent", borderColor: "rgba(255,255,255,.55)", color: "#fff", padding: "8px 14px" }}
          onClick={() => setUi({ ...ui, hideAmounts: !ui.hideAmounts })}
        >
          {ui.hideAmounts ? "👁 Mostrar" : "🙈 Ocultar"}
        </button>
      </div>
      <div className="row" style={{ marginTop: 14, alignItems: "flex-start" }}>
        <div className="grow">
          <div style={{ opacity: 0.85, fontSize: "0.85rem" }}>Ingresos</div>
          <div style={{ fontSize: "1.15rem", fontWeight: 700 }}>{money(sum.incomes)}</div>
        </div>
        <div className="grow">
          <div style={{ opacity: 0.85, fontSize: "0.85rem" }}>Balance</div>
          <div style={{ fontSize: "1.15rem", fontWeight: 700 }}>
            {sum.balance >= 0 ? "+" : "−"}{money(Math.abs(sum.balance))}
          </div>
        </div>
      </div>
      {budget > 0 && (
        <div style={{ marginTop: 16 }}>
          <div className="row" style={{ marginBottom: 6 }}>
            <span className="grow" style={{ opacity: 0.85, fontSize: "0.85rem" }}>Presupuesto</span>
            <span style={{ fontWeight: 700 }}>{money(sum.expenses)} de {money(budget)}</span>
          </div>
          <Bar value={sum.expenses} max={budget} color="#fff" />
        </div>
      )}
    </div>
  );

  const alerts = pending.length > 0 ? (
    <div
      className="card"
      style={{ background: "color-mix(in srgb, var(--warn) 18%, transparent)", cursor: "pointer" }}
      onClick={() => go("REVIEW")}
    >
      <div className="row">
        <span style={{ fontSize: "1.3rem" }}>🔔</span>
        <div className="grow">
          <div style={{ fontWeight: 700 }}>
            {pending.length} {pending.length === 1 ? "movimiento por revisar" : "movimientos por revisar"}
          </div>
          <div className="muted">Toca para registrarlos u omitirlos.</div>
        </div>
        <span className="muted" style={{ fontSize: "1.2rem" }}>›</span>
      </div>
    </div>
  ) : null;

  const byCategory = (
    <Card title="Gastos por categoría">
      {catRows.length === 0 ? (
        <Empty title="Sin gastos registrados este mes" />
      ) : catRows.map((r) => {
        const color = r.cat?.color ?? "#94A3B8";
        // Con presupuesto el % es del presupuesto; sin él, del total gastado del mes.
        const ratio = r.budget > 0 ? r.total / r.budget : sum.expenses > 0 ? r.total / sum.expenses : 0;
        return (
          <div key={r.id} style={{ padding: "8px 0" }}>
            <div className="row">
              <Badge icon={r.cat?.icon ?? "❔"} color={color} />
              <div className="grow">
                <div className="ellipsis" style={{ fontWeight: 600 }}>{r.cat?.name ?? "Sin categoría"}</div>
                <div className="muted ellipsis">
                  {pct(ratio)} · {r.count} mov.
                  {r.budget > 0 && ` · presupuesto ${money(r.budget)}`}
                </div>
              </div>
              <div className="amt-EXPENSE">{money(r.total)}</div>
            </div>
            <div style={{ marginTop: 6 }}>
              {r.budget > 0
                ? <BudgetBar spent={r.total} budget={r.budget} color={color} />
                : <Bar value={r.total} max={maxCat} color={color} />}
            </div>
            {r.concepts.length > 0 && (
              <div className="muted ellipsis" style={{ marginTop: 4 }}>
                {r.concepts.map((k, i) => `${i ? " · " : ""}${k.name} ${money(k.total)}`).join("")}
              </div>
            )}
          </div>
        );
      })}
    </Card>
  );

  const byBank = (
    <Card title="Por banco">
      {bankRows.length === 0 ? (
        <Empty title="Sin movimientos en este mes" />
      ) : bankRows.map((b) => (
        <div key={b.code} className="row" style={{ padding: "8px 0" }}>
          <span style={{ width: 10, height: 10, borderRadius: 5, background: bankColor(b.code), flexShrink: 0 }} />
          <div className="grow ellipsis" style={{ fontWeight: 600 }}>{bankName(b.code)}</div>
          {b.incomes > 0 && <span style={{ color: "var(--income)", fontWeight: 700, marginRight: 10 }}>+{money(b.incomes)}</span>}
          {b.expenses > 0 && <span className="amt-EXPENSE">−{money(b.expenses)}</span>}
        </div>
      ))}
    </Card>
  );

  const byRecent = (
    <Card title="Últimos movimientos" right={<button className="btn-text" onClick={() => go("MOVES")}>Ver todos</button>}>
      {recent.length === 0 ? (
        <Empty title="Aún no hay movimientos" hint="Usa el botón ＋ para registrar uno, o pega un mensaje del banco en Revisar." />
      ) : recent.map((t) => (
        <TxRow
          key={t.id}
          t={t}
          cat={catMap.get(t.categoryId ?? "")}
          con={conMap.get(t.conceptId ?? "")}
          onClick={() => openTx(t)}
        />
      ))}
    </Card>
  );

  return (
    <div className="screen">
      <MonthHeader
        label={monthLabel(month)}
        onPrev={() => setMonth(shiftMonth(month, -1))}
        onNext={() => setMonth(shiftMonth(month, 1))}
        canNext={canNext}
      />
      {ui.homeSections.map((s) => {
        if (s === "SUMMARY") return <div key={s}>{summary}</div>;
        if (s === "ALERTS") return alerts ? <div key={s}>{alerts}</div> : null;
        if (s === "CATEGORIES") return <div key={s}>{byCategory}</div>;
        if (s === "BANKS") return <div key={s}>{byBank}</div>;
        if (s === "RECENT") return <div key={s}>{byRecent}</div>;
        return null;
      })}
    </div>
  );
}