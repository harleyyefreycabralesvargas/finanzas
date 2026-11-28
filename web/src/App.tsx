import { useEffect, useMemo, useRef, useState } from "react";
import { db, requestPersistence, useLive } from "./core/db";
import { ACCENTS, DEFAULT_ALERTS, DEFAULT_UI, TABS, effectiveTabs } from "./core/defaults";
import { currentMonth, monthEnd, monthStart, privacy, sameMonth } from "./core/fmt";
import * as repo from "./core/repo";
import type { AlertSettings, Transaction, UiSettings } from "./core/types";
import { Sheet } from "./ui/components";
import { AppCtx, type AppData } from "./ui/store";
import TxEditor from "./ui/TxEditor";
import HomeScreen from "./screens/HomeScreen";
import MovesScreen from "./screens/MovesScreen";
import ReviewScreen from "./screens/ReviewScreen";
import CategoriesScreen from "./screens/CategoriesScreen";
import SettingsScreen from "./screens/SettingsScreen";
import CustomizeScreen from "./screens/CustomizeScreen";
import ShortcutGuide from "./screens/ShortcutGuide";

function useSystemDark() {
  const q = typeof matchMedia !== "undefined" ? matchMedia("(prefers-color-scheme: dark)") : null;
  const [dark, setDark] = useState(q?.matches ?? false);
  useEffect(() => {
    if (!q) return;
    const f = () => setDark(q.matches);
    q.addEventListener("change", f);
    return () => q.removeEventListener("change", f);
  }, [q]);
  return dark;
}

export default function App() {
  const [ui, setUiState] = useState<UiSettings>(DEFAULT_UI);
  const [alerts, setAlertsState] = useState<AlertSettings>(DEFAULT_ALERTS);
  const [ready, setReady] = useState(false);
  const [tab, setTab] = useState<string>("HOME");
  const [sub, setSub] = useState<string | null>(null);
  const [month, setMonth] = useState(currentMonth());
  const [editing, setEditing] = useState<{ tx: Transaction; isNew: boolean } | null>(null);
  const [toastMsg, setToastMsg] = useState<string | null>(null);

  useEffect(() => {
    (async () => {
      await repo.init();
      const u = await repo.getUi();
      setUiState(u);
      setAlertsState(await repo.getAlerts());
      setTab(u.startTab);
      setReady(true);
      requestPersistence();
      // Atajo de iPhone: abre la app con ?texto=<mensaje del banco>
      const texto = new URLSearchParams(location.search).get("texto");
      if (texto) {
        history.replaceState(null, "", location.pathname);
        const r = await repo.capture(texto);
        if (r.kind === "IGNORED") toast("Ese mensaje no parece un movimiento bancario");
        else setEditing({ tx: r.tx, isNew: false });
      }
    })();
  }, []);

  const systemDark = useSystemDark();
  const dark = ui.theme === "DARK" || (ui.theme === "SYSTEM" && systemDark);
  const accent = ACCENTS.find((a) => a.id === ui.accent) ?? ACCENTS[0];
  useEffect(() => {
    document.documentElement.dataset.theme = dark ? "dark" : "light";
    document.documentElement.style.setProperty("--accent", dark ? accent.dark : accent.light);
    document.documentElement.style.setProperty("--accent-strong", accent.light);
  }, [dark, accent]);
  privacy.mask = ui.hideAmounts;

  const range = [monthStart(month), monthEnd(month)];
  const monthTx = useLive(
    () => db.transactions.where("occurredAt").between(range[0], range[1], true, false).reverse()
      .filter((t) => !t.deleted && t.status !== "SKIPPED").toArray(),
    [range[0]], [] as Transaction[]);
  const pending = useLive(
    () => db.transactions.orderBy("occurredAt").reverse().filter((t) => !t.deleted && t.status === "PENDING").toArray(),
    [], [] as Transaction[]);
  const categories = useLive(async () => (await db.categories.toArray()).filter((c) => !c.deleted).sort((a, b) => a.sort - b.sort), [], []);
  const concepts = useLive(async () => (await db.concepts.toArray()).filter((c) => !c.deleted).sort((a, b) => a.name.localeCompare(b.name)), [], []);

  const toastTimer = useRef<number | undefined>(undefined);
  function toast(m: string) {
    setToastMsg(m);
    clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setToastMsg(null), 3000);
  }

  // Si la app quedó abierta y cambió el mes, pasar al mes nuevo (solo si se veía el mes en curso).
  const lastCurrent = useRef(currentMonth());
  useEffect(() => {
    const check = () => {
      if (document.visibilityState !== "visible") return;
      const now = currentMonth();
      if (!sameMonth(now, lastCurrent.current)) {
        setMonth((m) => (sameMonth(m, lastCurrent.current) ? now : m));
        lastCurrent.current = now;
      }
    };
    document.addEventListener("visibilitychange", check);
    return () => document.removeEventListener("visibilitychange", check);
  }, []);

  const tabs = effectiveTabs(ui);
  const data: AppData = useMemo(() => ({
    month, setMonth, monthTx, pending, categories, concepts,
    ui, setUi: (u) => { setUiState(u); repo.setUi(u); },
    alerts, setAlerts: (a) => { setAlertsState(a); repo.setAlerts(a); },
    openTx: (t, isNew = false) => setEditing({ tx: t, isNew }),
    go: (w) => { if (TABS.some((t) => t.id === w)) { setSub(null); setTab(w); } else setSub(w); },
    toast,
  }), [month, monthTx, pending, categories, concepts, ui, alerts]);

  if (!ready) return null;
  const current = tabs.includes(tab as never) ? tab : "SETTINGS";

  return (
    <AppCtx.Provider value={data}>
      <div className={"app" + (ui.compact ? " compact" : "")}>
        {sub === "UI" || sub === "ALERTS" ? <CustomizeScreen which={sub} onBack={() => setSub(null)} />
          : sub === "SHORTCUT" ? <ShortcutGuide onBack={() => setSub(null)} />
          : current === "HOME" ? <HomeScreen />
          : current === "MOVES" ? <MovesScreen />
          : current === "REVIEW" ? <ReviewScreen />
          : current === "CATEGORIES" ? <CategoriesScreen />
          : <SettingsScreen />}

        {ui.showFab && !sub && (current === "HOME" || current === "MOVES") && (
          <button className="fab" onClick={() => setEditing({ tx: repo.newManual(), isNew: true })}>＋ Registrar</button>
        )}

        <nav className="nav">
          <div className="nav-inner">
            {tabs.map((id) => {
              const t = TABS.find((x) => x.id === id)!;
              return (
                <button key={id} className={current === id && !sub ? "on" : ""} onClick={() => { setSub(null); setTab(id); }}>
                  <span className="ico">{t.icon}</span>
                  {ui.showTabLabels && <span>{t.label}</span>}
                  {id === "REVIEW" && pending.length > 0 && <span className="dot">{pending.length}</span>}
                </button>
              );
            })}
          </div>
        </nav>

        {editing && (
          <Sheet onClose={() => setEditing(null)}>
            <TxEditor key={editing.tx.id} tx={editing.tx} isNew={editing.isNew} onDone={(msg) => { setEditing(null); if (msg) toast(msg); }} />
          </Sheet>
        )}
        {toastMsg && <div className="toast">{toastMsg}</div>}
      </div>
    </AppCtx.Provider>
  );
}
