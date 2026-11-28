// Personalización: interfaz (tema, color, pestañas, inicio, más opciones) y reglas de registro automático.
import { useState } from "react";
import { ACCENTS, BANKS, DEFAULT_UI, HOME_SECTIONS, TABS, effectiveTabs } from "../core/defaults";
import { moneyRaw, parseInput } from "../core/fmt";
import type { HomeSection, TabId, UiSettings } from "../core/types";
import { Card, Pill, Switch } from "../ui/components";
import { useApp } from "../ui/store";
import MoneyInput from "../ui/MoneyInput";

/** Lista reordenable: primero las activas (en su orden), luego las inactivas. */
function ReorderList<T extends string>({ items, active, lockedId, onChange }: {
  items: { id: T; label: string; icon?: string }[];
  active: T[];
  /** Id que no se puede desactivar (Ajustes siempre está). */
  lockedId?: T;
  onChange: (next: T[]) => void;
}) {
  const on = items.filter((x) => active.includes(x.id)).sort((a, b) => active.indexOf(a.id) - active.indexOf(b.id));
  const off = items.filter((x) => !active.includes(x.id));

  function toggle(id: T) {
    if (active.includes(id)) return onChange(active.filter((x) => x !== id));
    const i = lockedId !== undefined ? active.indexOf(lockedId) : -1;
    onChange(i >= 0 ? [...active.slice(0, i), id, ...active.slice(i)] : [...active, id]);
  }
  function move(id: T, delta: number) {
    const i = active.indexOf(id);
    const j = i + delta;
    if (i < 0 || j < 0 || j >= active.length) return;
    const next = [...active];
    const tmp = next[i];
    next[i] = next[j];
    next[j] = tmp;
    onChange(next);
  }

  return (
    <div>
      {on.map((x, i) => (
        <div key={x.id} className="txrow" style={{ cursor: "default" }}>
          <input type="checkbox" checked disabled={x.id === lockedId} onChange={() => toggle(x.id)} />
          {x.icon && <span style={{ fontSize: "1.2rem" }}>{x.icon}</span>}
          <span className="grow ellipsis" style={{ fontWeight: 600 }}>{x.label}</span>
          {x.id !== lockedId && (
            <>
              <button className="btn-text" style={{ opacity: i === 0 ? 0.3 : 1 }} disabled={i === 0}
                onClick={() => move(x.id, -1)} aria-label="Subir">▲</button>
              <button className="btn-text" style={{ opacity: i === on.length - 1 ? 0.3 : 1 }} disabled={i === on.length - 1}
                onClick={() => move(x.id, 1)} aria-label="Bajar">▼</button>
            </>
          )}
        </div>
      ))}
      {off.map((x) => (
        <div key={x.id} className="txrow" style={{ cursor: "default", opacity: 0.65 }}>
          <input type="checkbox" checked={false} onChange={() => toggle(x.id)} />
          {x.icon && <span style={{ fontSize: "1.2rem" }}>{x.icon}</span>}
          <span className="grow ellipsis" style={{ fontWeight: 600 }}>{x.label}</span>
        </div>
      ))}
      {active.length === 0 && <div className="muted">Nada activo todavía.</div>}
    </div>
  );
}

const MODOS: { id: "ASK" | "AUTO_KNOWN" | "AUTO_ALL"; title: string; desc: string }[] = [
  { id: "ASK", title: "Preguntarme", desc: "Se abre para que elijas categoría antes de guardarlo." },
  { id: "AUTO_KNOWN", title: "Registrar solo lo conocido", desc: "Si ya registraste antes ese comercio o llave, se guarda solo." },
  { id: "AUTO_ALL", title: "Registrar todo automáticamente", desc: "Se guarda con la categoría sugerida; puedes cambiarla después." },
];

export default function CustomizeScreen({ which, onBack }: { which: "UI" | "ALERTS"; onBack: () => void }) {
  const { ui, setUi, alerts, setAlerts } = useApp();

  // SETTINGS siempre está activa, así que next[0] siempre existe.
  function setTabs(next: TabId[]) {
    const upd: UiSettings = { ...ui, tabs: next, startTab: next.includes(ui.startTab) ? ui.startTab : next[0] };
    setUi(upd);
  }
  function cambiarMin(n: number) {
    setAlerts({ ...alerts, minAmount: n });
  }

  return (
    <div className="screen">
      <div className="row">
        <button className="btn-text" onClick={onBack}>← Volver</button>
        <h1 className="grow" style={{ margin: 0, fontSize: "1.35rem", fontWeight: 700 }}>{which === "UI" ? "Interfaz" : "Reglas de registro"}</h1>
      </div>

      {which === "UI" ? (
        <>
          <Card title="Tema">
            <div className="wrap">
              {(["SYSTEM", "LIGHT", "DARK"] as const).map((t) => (
                <Pill key={t} on={ui.theme === t} onClick={() => setUi({ ...ui, theme: t })}>
                  {t === "SYSTEM" ? "Automático" : t === "LIGHT" ? "Claro" : "Oscuro"}
                </Pill>
              ))}
            </div>
          </Card>

          <Card title="Color principal">
            <div className="wrap" style={{ gap: 12 }}>
              {ACCENTS.map((a) => (
                <button key={a.id} onClick={() => setUi({ ...ui, accent: a.id })} style={{ background: "none", border: "none", padding: 0, cursor: "pointer" }}>
                  <div style={{ width: 40, height: 40, borderRadius: "50%", background: a.light, border: `3px solid ${a.id === ui.accent ? "var(--text)" : "transparent"}` }} />
                  <div className="muted" style={{ fontSize: "0.7rem", marginTop: 4 }}>{a.name}</div>
                </button>
              ))}
            </div>
          </Card>

          <Card title="Menú de abajo">
            <div className="muted" style={{ marginBottom: 6 }}>Marca las pestañas que quieras ver y ordénalas con ▲ ▼.</div>
            <ReorderList<TabId>
              items={TABS.map((t) => ({ id: t.id, label: t.label, icon: t.icon }))}
              active={effectiveTabs(ui)}
              lockedId="SETTINGS"
              onChange={setTabs}
            />
            <div className="muted" style={{ marginTop: 6 }}>Ajustes siempre está disponible.</div>
          </Card>

          <Card title="Pestaña al abrir la app">
            <div className="wrap">
              {effectiveTabs(ui).map((id) => {
                const t = TABS.find((x) => x.id === id)!;
                return (
                  <Pill key={id} on={ui.startTab === id} onClick={() => setUi({ ...ui, startTab: id })}>
                    {t.icon} {t.label}
                  </Pill>
                );
              })}
            </div>
          </Card>

          <Card title="Pantalla de Inicio">
            <div className="muted" style={{ marginBottom: 6 }}>Elige qué bloques aparecen en Inicio y en qué orden.</div>
            <ReorderList<HomeSection>
              items={HOME_SECTIONS.map((s) => ({ id: s.id, label: s.label }))}
              active={ui.homeSections}
              onChange={(next) => setUi({ ...ui, homeSections: next })}
            />
          </Card>

          <Card title="Más opciones">
            <Switch checked={ui.showTabLabels} onChange={(v) => setUi({ ...ui, showTabLabels: v })}
              label="Mostrar nombres en el menú" />
            <Switch checked={ui.hideAmounts} onChange={(v) => setUi({ ...ui, hideAmounts: v })}
              label="Ocultar montos (modo privado)" hint="Muestra $ •••• en vez de los valores." />
            <Switch checked={ui.compact} onChange={(v) => setUi({ ...ui, compact: v })}
              label="Listas compactas" />
            <Switch checked={ui.showFab} onChange={(v) => setUi({ ...ui, showFab: v })}
              label="Botón flotante Registrar" />
          </Card>

          <button className="btn-text" onClick={() => setUi(DEFAULT_UI)}>Restaurar valores por defecto</button>
        </>
      ) : (
        <>
          <div className="muted">
            En iPhone y PC los movimientos llegan cuando pegas un mensaje o por el Atajo de iPhone.
            Estas reglas deciden qué pasa con ellos.
          </div>

          <Card title="¿Qué hacer con un movimiento detectado?">
            <div role="radiogroup">
              {MODOS.map((m) => {
                const sel = alerts.mode === m.id;
                return (
                  <div
                    key={m.id} role="radio" aria-checked={sel}
                    onClick={() => setAlerts({ ...alerts, mode: m.id })}
                    className="row"
                    style={{
                      alignItems: "flex-start", cursor: "pointer", marginBottom: 8,
                      border: `1px solid ${sel ? "var(--accent)" : "var(--border)"}`,
                      background: sel ? "var(--surface-2)" : "transparent",
                      borderRadius: 14, padding: 10,
                    }}
                  >
                    <span style={{ fontSize: "1.1rem", color: sel ? "var(--accent)" : "var(--muted)" }}>{sel ? "●" : "○"}</span>
                    <span className="grow">
                      <span style={{ fontWeight: 700, display: "block" }}>{m.title}</span>
                      <span className="muted">{m.desc}</span>
                    </span>
                  </div>
                );
              })}
            </div>
          </Card>

          <Card title="Bancos">
            <div className="muted" style={{ marginBottom: 6 }}>Solo de estos bancos se toman los movimientos.</div>
            <div className="wrap">
              {BANKS.filter((b) => b.code !== "EFECTIVO" && b.code !== "OTRO").map((b) => (
                <Pill key={b.code} on={alerts.enabledBanks.includes(b.code)} color={b.color}
                  onClick={() => setAlerts({
                    ...alerts,
                    enabledBanks: alerts.enabledBanks.includes(b.code)
                      ? alerts.enabledBanks.filter((x) => x !== b.code)
                      : [...alerts.enabledBanks, b.code],
                  })}>
                  {b.name}
                </Pill>
              ))}
            </div>
          </Card>

          <Card title="Monto mínimo">
            <div className="row" style={{ border: "1px solid var(--border)", borderRadius: 12, padding: "6px 12px" }}>
              <span style={{ color: "var(--muted)" }}>$</span>
              <MoneyInput
                className="grow" placeholder="0" value={alerts.minAmount} onChange={cambiarMin}
                style={{ border: "none", outline: "none", background: "none", fontSize: 20, fontWeight: 700 }}
              />
            </div>
            <div className="muted" style={{ marginTop: 6 }}>0 = sin mínimo.</div>
            {alerts.minAmount > 0 && (
              <div className="wrap" style={{ marginTop: 10 }}>
                <Pill on={alerts.belowMinAction === "SILENT"} onClick={() => setAlerts({ ...alerts, belowMinAction: "SILENT" })}>
                  Dejar en Revisar
                </Pill>
                <Pill on={alerts.belowMinAction === "AUTO"} onClick={() => setAlerts({ ...alerts, belowMinAction: "AUTO" })}>
                  Registrar solo
                </Pill>
                <Pill on={alerts.belowMinAction === "IGNORE"} onClick={() => setAlerts({ ...alerts, belowMinAction: "IGNORE" })}>
                  Ignorar
                </Pill>
              </div>
            )}
          </Card>
        </>
      )}
    </div>
  );
}