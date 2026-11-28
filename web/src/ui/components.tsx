// Componentes compartidos por todas las pantallas (imitar este estilo).
import type { ReactNode } from "react";
import { bankColor, bankName } from "../core/defaults";
import { money, time } from "../core/fmt";
import type { Category, Concept, Transaction, TxType } from "../core/types";

export function Card({ title, right, children }: { title?: string; right?: ReactNode; children: ReactNode }) {
  return (
    <section className="card">
      {title && (
        <div className="row" style={{ marginBottom: 10 }}>
          <h3 className="grow" style={{ margin: 0 }}>{title}</h3>
          {right}
        </div>
      )}
      {children}
    </section>
  );
}

export function Pill({ children, on, color, onClick }: { children: ReactNode; on?: boolean; color?: string; onClick?: () => void }) {
  return (
    <button className={"pill" + (on ? " on" : "")} style={color ? ({ "--pill": color } as React.CSSProperties) : undefined} onClick={onClick}>
      {children}
    </button>
  );
}

export function Switch({ checked, onChange, label, hint }: { checked: boolean; onChange: (v: boolean) => void; label: string; hint?: string }) {
  return (
    <label className="row" style={{ padding: "6px 0", cursor: "pointer" }}>
      <span className="grow">
        <span style={{ fontWeight: 500 }}>{label}</span>
        {hint && <div className="muted">{hint}</div>}
      </span>
      <input type="checkbox" className="switch" checked={checked} onChange={(e) => onChange(e.target.checked)} />
    </label>
  );
}

export function Badge({ icon, color }: { icon: string; color: string }) {
  return <span className="badge" style={{ background: color + "2e" }}>{icon}</span>;
}

export function Bar({ value, max, color }: { value: number; max: number; color: string }) {
  const f = max > 0 ? Math.min(1, value / max) : 0;
  return <div className="bar"><div style={{ width: `${Math.max(2, f * 100)}%`, background: color }} /></div>;
}

export function BudgetBar({ spent, budget, color }: { spent: number; budget: number; color: string }) {
  const f = budget > 0 ? spent / budget : 0;
  const c = f > 1 ? "var(--expense)" : f > 0.85 ? "var(--warn)" : color;
  return <Bar value={spent} max={budget} color={c} />;
}

export function amountText(t: Pick<Transaction, "type" | "amount">): string {
  return t.type === "INCOME" ? "+" + money(t.amount) : t.type === "TRANSFER" ? "⇄ " + money(t.amount) : "−" + money(t.amount);
}

/** Lo importante primero: qué fue (nota o concepto); si no, comercio o categoría. */
export function txTitle(t: Transaction, cat?: Category, con?: Concept): string {
  const s = t.note?.trim() || con?.name || t.merchant || cat?.name || "Movimiento";
  return s.charAt(0).toUpperCase() + s.slice(1);
}
export function txSubtitle(t: Transaction, cat?: Category, con?: Concept, withTime = true): string {
  const title = txTitle(t, cat, con);
  return [
    t.merchant && t.merchant !== title ? t.merchant : null,
    cat ? (con && con.name !== title ? `${cat.name} › ${con.name}` : cat.name) : null,
    bankName(t.bank),
    withTime ? time(t.occurredAt) : null,
  ].filter(Boolean).join(" · ");
}

export function TxRow({ t, cat, con, onClick }: { t: Transaction; cat?: Category; con?: Concept; onClick: () => void }) {
  return (
    <div className="txrow" onClick={onClick}>
      <Badge icon={cat?.icon ?? "❔"} color={cat?.color ?? "#94a3b8"} />
      <div className="grow">
        <div className="ellipsis" style={{ fontWeight: 600 }}>{txTitle(t, cat, con)}</div>
        <div className="muted ellipsis">
          <span style={{ display: "inline-block", width: 8, height: 8, borderRadius: 4, background: bankColor(t.bank), marginRight: 5 }} />
          {txSubtitle(t, cat, con)}
        </div>
      </div>
      <div style={{ textAlign: "right" }}>
        <div className={"amt-" + t.type}>{amountText(t)}</div>
        {t.status === "PENDING" && <div style={{ color: "var(--warn)", fontSize: "0.75rem" }}>Por revisar</div>}
      </div>
    </div>
  );
}

export function Empty({ title, hint }: { title: string; hint?: string }) {
  return (
    <div style={{ textAlign: "center", padding: "28px 12px" }}>
      <div style={{ fontWeight: 600 }}>{title}</div>
      {hint && <div className="muted">{hint}</div>}
    </div>
  );
}

export function MonthHeader({ label, onPrev, onNext, canNext }: { label: string; onPrev: () => void; onNext: () => void; canNext: boolean }) {
  return (
    <div className="row" style={{ justifyContent: "center" }}>
      <button className="btn-text" onClick={onPrev} aria-label="Mes anterior">◀</button>
      <div style={{ width: 180, textAlign: "center", fontWeight: 700 }}>{label}</div>
      <button className="btn-text" onClick={onNext} disabled={!canNext} aria-label="Mes siguiente" style={{ opacity: canNext ? 1 : 0.3 }}>▶</button>
    </div>
  );
}

export function Sheet({ onClose, children }: { onClose: () => void; children: ReactNode }) {
  return (
    <div
      className="sheet-bg"
      onMouseDown={(e) => { (e.currentTarget as HTMLElement).dataset.down = String(e.target === e.currentTarget); }}
      onClick={(e) => { if (e.target === e.currentTarget && (e.currentTarget as HTMLElement).dataset.down === "true") onClose(); }}
    >
      <div className="sheet">{children}</div>
    </div>
  );
}

export const typeLabel = (t: TxType) => (t === "INCOME" ? "Ingreso" : t === "TRANSFER" ? "Entre cuentas" : "Gasto");
