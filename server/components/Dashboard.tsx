"use client";

import { useCallback, useEffect, useState } from "react";
import type { Category, Concept, Transaction } from "@/lib/types";
import { api } from "@/lib/api";
import { currentMonth } from "@/lib/money";
import { Logo } from "./ui";
import SummaryTab from "./SummaryTab";
import TransactionsTab from "./TransactionsTab";
import ReviewTab from "./ReviewTab";
import CategoriesTab from "./CategoriesTab";
import ReportTab from "./ReportTab";

type Tab = "summary" | "transactions" | "review" | "categories" | "report";

const ico = (d: React.ReactNode) => (
  <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" strokeWidth={2} strokeLinecap="round" strokeLinejoin="round">
    {d}
  </svg>
);

const TABS: { id: Tab; label: string; icon: React.ReactNode }[] = [
  { id: "summary", label: "Resumen", icon: ico(<path d="M4 20V10M10 20V4M16 20v-7M22 20H2" />) },
  { id: "transactions", label: "Movimientos", icon: ico(<path d="M7 4v16M7 20l-3-3M7 20l3-3M17 20V4M17 4l-3 3M17 4l3 3" />) },
  { id: "review", label: "Por revisar", icon: ico(<><circle cx="11" cy="11" r="7" /><path d="m20 20-3.5-3.5" /></>) },
  { id: "categories", label: "Categorías", icon: ico(<><path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z" /></>) },
  { id: "report", label: "Reporte", icon: ico(<><rect x="3" y="5" width="18" height="14" rx="2" /><path d="m3 7 9 6 9-6" /></>) },
];

export interface TabProps {
  cats: Category[];
  concepts: Concept[];
  /** Recarga categorías y conceptos. */
  reloadCats: () => Promise<void>;
  month: string;
  setMonth: (m: string) => void;
  /** Avisar que algo cambió (refresca el contador de pendientes). */
  onChanged: () => void;
  version: number;
}

export default function Dashboard() {
  const [tab, setTab] = useState<Tab>("summary");
  const [cats, setCats] = useState<Category[]>([]);
  const [concepts, setConcepts] = useState<Concept[]>([]);
  const [month, setMonth] = useState(() => currentMonth());
  const [pending, setPending] = useState<number | null>(null);
  const [version, setVersion] = useState(0);
  const [error, setError] = useState("");

  const reloadCats = useCallback(async () => {
    try {
      const [j, k] = await Promise.all([
        api<{ categories: Category[] }>("/api/admin/categories"),
        api<{ concepts: Concept[] }>("/api/admin/concepts"),
      ]);
      setCats(j.categories);
      setConcepts(k.concepts);
      setError("");
    } catch (e) {
      setError((e as Error).message);
    }
  }, []);

  const reloadPending = useCallback(async () => {
    try {
      const j = await api<{ transactions: Transaction[] }>("/api/admin/transactions?status=PENDING");
      setPending(j.transactions.length);
    } catch {}
  }, []);

  useEffect(() => {
    reloadCats();
  }, [reloadCats]);
  useEffect(() => {
    reloadPending();
  }, [reloadPending, version, tab]);

  useEffect(() => {
    try {
      const t = localStorage.getItem("fin_tab") as Tab | null;
      if (t && TABS.some((x) => x.id === t)) setTab(t);
    } catch {}
  }, []);
  useEffect(() => {
    try {
      localStorage.setItem("fin_tab", tab);
    } catch {}
  }, [tab]);

  const onChanged = useCallback(() => setVersion((v) => v + 1), []);

  async function logout() {
    await fetch("/api/auth/logout", { method: "POST" }).catch(() => {});
    window.location.href = "/login";
  }

  const props: TabProps = { cats, concepts, reloadCats, month, setMonth, onChanged, version };

  const tabButtons = TABS.map((t) => (
    <TabButton
      key={t.id}
      active={tab === t.id}
      onClick={() => setTab(t.id)}
      icon={t.icon}
      label={t.label}
      badge={t.id === "review" && pending ? pending : undefined}
    />
  ));

  return (
    <div className="min-h-[100dvh] flex flex-col">
      <header className="sticky top-0 z-[1000] border-b border-white/10 bg-[#0F1511]">
        <div className="flex items-center gap-3 px-4 h-14 max-w-6xl mx-auto w-full">
          <Logo size={34} />
          <h1 className="text-lg font-semibold tracking-tight whitespace-nowrap">Mis Finanzas</h1>
          <nav className="hidden lg:flex items-center gap-1 ml-6">{tabButtons}</nav>
          <div className="ml-auto flex items-center gap-2">
            {error && <span className="hidden sm:inline text-xs text-rose-400 max-w-[240px] truncate">{error}</span>}
            <button onClick={logout} className="btn !px-3" title="Cerrar sesión">
              <svg viewBox="0 0 24 24" width="16" height="16" fill="none" stroke="currentColor" strokeWidth={2}>
                <path d="M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 17l5-5-5-5M15 12H3" strokeLinecap="round" strokeLinejoin="round" />
              </svg>
              <span className="hidden sm:inline">Salir</span>
            </button>
          </div>
        </div>
        <nav className="lg:hidden flex gap-1 px-2 pb-2 overflow-x-auto no-scrollbar">{tabButtons}</nav>
      </header>
      {error && <p className="sm:hidden text-xs text-rose-400 px-4 pt-2">{error}</p>}

      <main className="flex-1 w-full max-w-6xl mx-auto px-3 sm:px-4 py-4 sm:py-6">
        {tab === "summary" && <SummaryTab {...props} goReview={() => setTab("review")} />}
        {tab === "transactions" && <TransactionsTab {...props} />}
        {tab === "review" && <ReviewTab {...props} />}
        {tab === "categories" && <CategoriesTab {...props} />}
        {tab === "report" && <ReportTab {...props} />}
      </main>
    </div>
  );
}

function TabButton({
  active,
  onClick,
  icon,
  label,
  badge,
}: {
  active: boolean;
  onClick: () => void;
  icon: React.ReactNode;
  label: string;
  badge?: number;
}) {
  return (
    <button
      onClick={onClick}
      className={`flex items-center gap-2 rounded-xl px-3 py-1.5 text-sm font-medium whitespace-nowrap transition-colors ${
        active
          ? "bg-emerald-500/15 text-emerald-200 ring-1 ring-inset ring-emerald-400/30"
          : "text-slate-400 hover:text-slate-200 hover:bg-white/5"
      }`}
    >
      {icon}
      {label}
      {badge ? (
        <span className="rounded-full bg-amber-400 text-slate-950 text-[11px] font-bold px-1.5 min-w-[1.25rem] text-center">{badge}</span>
      ) : null}
    </button>
  );
}
