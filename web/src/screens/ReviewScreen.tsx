import { useState } from "react";
import * as repo from "../core/repo";
import { dateTime } from "../core/fmt";
import { useApp } from "../ui/store";
import { Card, Badge, Empty } from "../ui/components";
import { txTitle, txSubtitle, amountText } from "../ui/components";
import type { Category, Concept } from "../core/types";

export default function ReviewScreen() {
  const { pending, categories, concepts, openTx, go, toast } = useApp();
  const [texto, setTexto] = useState("");

  async function pegar() {
    try {
      const t = await navigator.clipboard.readText();
      setTexto(t);
    } catch {
      toast("Mantén presionado el cuadro y elige Pegar");
    }
  }

  async function leer() {
    const r = await repo.capture(texto);
    if (r.kind === "IGNORED") {
      toast("Ese mensaje no parece un movimiento de banco");
      return;
    }
    if (r.kind === "DUPLICATE") {
      toast("Ese mensaje ya estaba registrado");
    }
    setTexto("");
    openTx(r.tx);
  }

  const ready = pending.filter((t) => t.amount > 0 && !!t.categoryId).length;

  async function registrarTodos() {
    const n = await repo.confirmAllPending();
    toast(n === 1 ? "1 movimiento registrado" : `${n} movimientos registrados`);
  }

  return (
    <div className="screen">
      <h1 className="title">Por revisar</h1>
      <p className="muted">Movimientos detectados de tus bancos. Regístralos con una categoría u omítelos.</p>

      <Card title="Pegar mensaje del banco">
        <textarea
          className="input"
          rows={3}
          placeholder="Pega aquí el SMS o la notificación del banco…"
          value={texto}
          onChange={(e) => setTexto(e.target.value)}
        />
        <div className="row" style={{ marginTop: 10, gap: 8 }}>
          <button className="btn-text" onClick={pegar} aria-label="Pegar del portapapeles">
            📋 Pegar del portapapeles
          </button>
          <button className="btn btn-primary" onClick={leer}>Leer mensaje</button>
        </div>
        <div style={{ marginTop: 10 }}>
          <button className="btn-text" onClick={() => go("SHORTCUT")}>
            ¿Cómo hacerlo automático en iPhone?
          </button>
        </div>
      </Card>

      {ready > 1 && (
        <button className="btn btn-primary" onClick={registrarTodos}>
          Registrar {ready} con la categoría sugerida{ready < pending.length ? ` (${pending.length - ready} sin valor o categoría)` : ""}
        </button>
      )}

      {pending.length === 0 ? (
        <Empty title="¡Todo al día! 🎉" hint="No hay movimientos pendientes." />
      ) : (
        <div style={{ display: "flex", flexDirection: "column", gap: 10 }}>
          {pending.map((t) => {
            const cat = categories.find((c) => c.id === t.categoryId);
            const con = concepts.find((c) => c.id === t.conceptId);
            const hasCat = !!cat;
            const sugeridoNombre = con ? con.name : cat ? cat.name : "—";
            const sugeridoConcepto = con ? con.name : "—";
            return (
              <Card key={t.id}>
                <div className="row" style={{ alignItems: "flex-start" }}>
                  <Badge icon={cat?.icon ?? "❔"} color={cat?.color ?? "#94a3b8"} />
                  <div className="grow">
                    <div style={{ fontWeight: 600 }}>
                      {txTitle(t, cat as Category | undefined, con as Concept | undefined)}
                    </div>
                    <div className="muted" style={{ fontSize: "0.8rem" }}>
                      {txSubtitle(t, cat as Category | undefined, con as Concept | undefined, false)}
                      {" · "}
                      {dateTime(t.occurredAt)}
                    </div>
                  </div>
                  <div style={{ textAlign: "right" }}>
                    <div className={"amt-" + t.type}>{amountText(t)}</div>
                  </div>
                </div>

                <div className="muted" style={{ marginTop: 6, fontSize: "0.85rem" }}>
                  Sugerido: {cat?.icon ?? "❔"} {cat?.name ?? "—"} › {sugeridoConcepto}
                </div>

                {t.raw && (
                  <div
                    className="muted"
                    style={{
                      marginTop: 6,
                      fontSize: "0.8rem",
                      whiteSpace: "pre-wrap",
                      display: "-webkit-box",
                      WebkitLineClamp: 3,
                      WebkitBoxOrient: "vertical",
                      overflow: "hidden",
                    }}
                  >
                    {t.raw}
                  </div>
                )}

                <div className="row" style={{ marginTop: 10 }}>
                  <button className="btn" onClick={() => repo.skip(t.id)}>
                    Omitir
                  </button>
                  <button className="btn" onClick={() => openTx(t)}>
                    Elegir…
                  </button>
                  {t.amount === 0 ? (
                    <button className="btn btn-primary" onClick={() => openTx(t)}>
                      Poner valor
                    </button>
                  ) : (
                    <button
                      className="btn btn-primary"
                      disabled={!hasCat || t.amount === 0}
                      onClick={() => repo.confirm(t.id)}
                    >
                      Registrar
                    </button>
                  )}
                </div>
              </Card>
            );
          })}
        </div>
      )}
    </div>
  );
}
