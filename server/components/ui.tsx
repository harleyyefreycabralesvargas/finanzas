"use client";

import { useEffect } from "react";
import { monthLabel, shiftMonth } from "@/lib/money";
import { bankColor, bankName } from "@/lib/types";

export function Logo({ size = 32 }: { size?: number }) {
  return (
    <div
      className="rounded-xl bg-emerald-600 flex items-center justify-center shrink-0"
      style={{ width: size, height: size }}
    >
      <svg viewBox="0 0 24 24" width={size * 0.6} height={size * 0.6} fill="none" stroke="white" strokeWidth={2}>
        <path d="M4 7.5A2.5 2.5 0 0 1 6.5 5H17v3" strokeLinecap="round" strokeLinejoin="round" />
        <rect x="3.5" y="8" width="17" height="11" rx="2.5" strokeLinejoin="round" />
        <circle cx="16" cy="13.5" r="1.6" fill="white" stroke="none" />
      </svg>
    </div>
  );
}

export function Spinner({ className = "" }: { className?: string }) {
  return (
    <span
      className={`inline-block w-4 h-4 rounded-full border-2 border-white/20 border-t-white/80 animate-spin ${className}`}
    />
  );
}

export function EmptyState({ title, children }: { title: string; children?: React.ReactNode }) {
  return (
    <div className="text-center py-12 px-6 text-slate-400">
      <p className="text-slate-200 font-medium">{title}</p>
      {children && <div className="text-sm mt-1">{children}</div>}
    </div>
  );
}

export function Loading() {
  return (
    <div className="flex items-center justify-center gap-2 py-16 text-slate-400 text-sm">
      <Spinner /> Cargando…
    </div>
  );
}

export function ErrorBox({ msg }: { msg: string }) {
  if (!msg) return null;
  return <p className="rounded-xl border border-rose-400/30 bg-rose-500/10 px-3 py-2 text-sm text-rose-300">{msg}</p>;
}

export function MonthPicker({ month, onChange }: { month: string; onChange: (m: string) => void }) {
  return (
    <div className="inline-flex items-center gap-1 rounded-xl bg-white/5 border border-white/10 p-1">
      <button className="rounded-lg px-2.5 py-1 hover:bg-white/10" onClick={() => onChange(shiftMonth(month, -1))} title="Mes anterior">
        ◀
      </button>
      <span className="min-w-[9.5rem] text-center text-sm font-medium capitalize">{monthLabel(month)}</span>
      <button className="rounded-lg px-2.5 py-1 hover:bg-white/10" onClick={() => onChange(shiftMonth(month, 1))} title="Mes siguiente">
        ▶
      </button>
    </div>
  );
}

export function BankBadge({ bank }: { bank: string }) {
  const c = bankColor(bank);
  return (
    <span className="chip" style={{ borderColor: c + "66", color: c, background: c + "1a" }}>
      {bankName(bank)}
    </span>
  );
}

export function Modal({
  title,
  onClose,
  children,
}: {
  title: string;
  onClose: () => void;
  children: React.ReactNode;
}) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && onClose();
    window.addEventListener("keydown", onKey);
    const prev = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = prev;
    };
  }, [onClose]);
  return (
    <div className="fixed inset-0 z-[2000] flex items-end sm:items-center justify-center bg-black/70" onClick={onClose}>
      <div
        className="card w-full sm:max-w-lg max-h-[92dvh] overflow-y-auto rounded-b-none sm:rounded-2xl p-5"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-lg font-semibold">{title}</h2>
          <button className="btn !px-2.5 !py-1" onClick={onClose} title="Cerrar">
            ✕
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

/** Input de pesos: solo dígitos, muestra separadores de miles. */
export function MoneyInput({
  value,
  onChange,
  autoFocus,
}: {
  value: number;
  onChange: (n: number) => void;
  autoFocus?: boolean;
}) {
  return (
    <div className="relative">
      <span className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-500 text-sm">$</span>
      <input
        className="input pl-7 tabular-nums"
        inputMode="numeric"
        autoFocus={autoFocus}
        value={value ? value.toLocaleString("es-CO") : ""}
        placeholder="0"
        onChange={(e) => {
          const digits = e.target.value.replace(/\D/g, "").slice(0, 13);
          onChange(digits ? Number(digits) : 0);
        }}
      />
    </div>
  );
}
