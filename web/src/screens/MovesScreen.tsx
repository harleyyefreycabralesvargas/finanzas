import { useMemo, useState } from "react";
import { BANKS } from "../core/defaults";
import { monthLabel, shiftMonth, sameMonth, currentMonth, dayKey, dayHeader, money } from "../core/fmt";
import { norm } from "../core/parser";
import { useApp } from "../ui/store";
import { MonthHeader, Pill, TxRow, Empty } from "../ui/components";


export default function MovesScreen() {
  const { month, setMonth, monthTx, categories, concepts, openTx } = useApp();
  const [search, setSearch] = useState("");
  const [typeFilter, setTypeFilter] = useState<string>("ALL");
  const [bankFilter, setBankFilter] = useState<string | null>(null);
  const [catFilter, setCatFilter] = useState<string | null>(null);

  const catsById = useMemo(() => {
    const m = new Map<string, (typeof categories)[0]>();
    for (const c of categories) m.set(c.id, c);
    return m;
  }, [categories]);

  const consById = useMemo(() => {
    const m = new Map<string, (typeof concepts)[0]>();
    for (const c of concepts) m.set(c.id, c);
    return m;
  }, [concepts]);

  const filtered = useMemo(() => {
    const s = norm(search.trim());
    const fType: string | null = typeFilter === "ALL" ? null : typeFilter;
    return monthTx.filter((t) => {
      if (bankFilter !== null && t.bank !== bankFilter) return false;
      if (catFilter !== null && t.categoryId !== catFilter) return false;
      if (fType !== null && t.type !== fType) return false;
      if (s) {
        const catName = t.categoryId ? catsById.get(t.categoryId)?.name ?? "" : "";
        const conName = t.conceptId ? consById.get(t.conceptId)?.name ?? "" : "";
        const text = norm((t.merchant ?? "") + " " + (t.note ?? "") + " " + catName + " " + conName);
        if (!text.includes(s)) return false;
      }
      return true;
    });
  }, [monthTx, bankFilter, catFilter, typeFilter, search, catsById, consById]);

  const grouped = useMemo(() => {
    const map = new Map<number, typeof filtered>();
    for (const t of filtered) {
      const k = dayKey(t.occurredAt);
      if (!map.has(k)) map.set(k, []);
      map.get(k)!.push(t);
    }
    const keys = Array.from(map.keys()).sort((a, b) => b - a);
    const out: { key: number; txs: typeof filtered }[] = [];
    for (const k of keys) out.push({ key: k, txs: map.get(k)! });
    return out;
  }, [filtered]);

  const totalExpense = useMemo(
    () => filtered.filter((t) => t.type === "EXPENSE" && t.status === "CONFIRMED").reduce((sum, t) => sum + t.amount, 0),
    [filtered]
  );
  const totalIncome = useMemo(
    () => filtered.filter((t) => t.type === "INCOME" && t.status === "CONFIRMED").reduce((sum, t) => sum + t.amount, 0),
    [filtered]
  );

  return (
    <div className="screen">
      <MonthHeader
        label={monthLabel(month)}
        onPrev={() => setMonth(shiftMonth(month, -1))}
        onNext={() => setMonth(shiftMonth(month, 1))}
        canNext={!sameMonth(month, currentMonth())}
      />

      <input
        className="input"
        placeholder="Buscar comercio, nota, categoría…"
        value={search}
        onChange={(e) => setSearch(e.target.value)}
      />

      <div className="wrap">
        <Pill on={typeFilter === "ALL"} onClick={() => setTypeFilter("ALL")}>Todos</Pill>
        <Pill on={typeFilter === "EXPENSE"} onClick={() => setTypeFilter("EXPENSE")}>Gastos</Pill>
        <Pill on={typeFilter === "INCOME"} onClick={() => setTypeFilter("INCOME")}>Ingresos</Pill>
        <Pill on={typeFilter === "TRANSFER"} onClick={() => setTypeFilter("TRANSFER")}>Entre cuentas</Pill>
      </div>

      <div className="wrap">
        {BANKS.map((b) => (
          <Pill
            key={b.code}
            on={bankFilter === b.code}
            color={b.color}
            onClick={() => setBankFilter(bankFilter === b.code ? null : b.code)}
          >
            {b.name}
          </Pill>
        ))}
      </div>

      <div className="wrap">
        {categories
          .filter((c) => !c.archived && !c.deleted)
          .map((c) => (
            <Pill
              key={c.id}
              on={catFilter === c.id}
              color={c.color}
              onClick={() => setCatFilter(catFilter === c.id ? null : c.id)}
            >
              {c.icon} {c.name}
            </Pill>
          ))}
      </div>

      <div className="row muted" style={{ justifyContent: "space-between" }}>
        <span>{filtered.length} movimientos</span>
        <span>
          −{money(totalExpense)} +{money(totalIncome)}
        </span>
      </div>

      {filtered.length === 0 ? (
        <Empty title="No hay movimientos" hint="Cambia el mes o los filtros." />
      ) : (
        <div style={{ display: "flex", flexDirection: "column", gap: 8 }}>
          {grouped.map(({ key, txs }) => (
            <div key={key}>
              <div className="muted" style={{ fontWeight: 700, marginBottom: 4 }}>
                {dayHeader(txs[0].occurredAt)}
              </div>
              {txs.map((t) => (
                <TxRow
                  key={t.id}
                  t={t}
                  cat={catsById.get(t.categoryId ?? "")}
                  con={t.conceptId ? consById.get(t.conceptId) : undefined}
                  onClick={() => openTx(t)}
                />
              ))}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
