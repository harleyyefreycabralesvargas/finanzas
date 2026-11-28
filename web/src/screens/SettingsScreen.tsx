// Ajustes: personalización, atajo de iPhone, tu nombre, respaldo y empezar de cero.
import { useEffect, useRef, useState, type ChangeEvent } from "react";
import * as repo from "../core/repo";
import { Card, Sheet, Switch } from "../ui/components";
import { useApp } from "../ui/store";
import terminos from "../legal/TERMINOS.md?raw";
import privacidad from "../legal/PRIVACIDAD.md?raw";
import licencia from "../legal/LICENCIA.md?raw";

const TEXTOS_LEGALES = [
  { id: "terminos", titulo: "Términos", texto: terminos },
  { id: "privacidad", titulo: "Privacidad", texto: privacidad },
  { id: "licencia", titulo: "Licencia", texto: licencia }
];

/** **negrita** y `código` dentro de una línea. */
function enLinea(t: string) {
  return t
    .replace(/`/g, "")
    .split("**")
    .map((trozo, i) => (i % 2 === 1 ? <strong key={i}>{trozo}</strong> : trozo));
}

/** Markdown mínimo: #/##/### títulos, "- " viñetas, **negrita** y párrafos. */
function Markdown({ texto }: { texto: string }) {
  return (
    <div style={{ display: "grid", gap: 6, lineHeight: 1.45 }}>
      {texto.split("\n").map((l, i) => {
        const t = l.trimEnd();
        if (!t.trim()) return <div key={i} style={{ height: 4 }} />;
        if (t.startsWith("### ")) return <div key={i} style={{ fontWeight: 700, marginTop: 6 }}>{enLinea(t.slice(4))}</div>;
        if (t.startsWith("## ")) return <h3 key={i} style={{ margin: "10px 0 0" }}>{enLinea(t.slice(3))}</h3>;
        if (t.startsWith("# ")) return <h2 key={i} style={{ margin: 0 }}>{enLinea(t.slice(2))}</h2>;
        if (t.startsWith("- ") || t.startsWith("* "))
          return (
            <div key={i} style={{ display: "flex", gap: 8 }}>
              <span>•</span>
              <span>{enLinea(t.slice(2))}</span>
            </div>
          );
        return <div key={i}>{enLinea(t)}</div>;
      })}
    </div>
  );
}

/** Hoy en Colombia (UTC-5) como "YYYY-MM-DD", para el nombre del respaldo. */
const hoyISO = () => new Date(Date.now() - 5 * 3600 * 1000).toISOString().slice(0, 10);

/** Fila que abre otra pantalla: ícono grande, título, descripción y chevron. */
function LinkRow({ icon, title, desc, onClick }: { icon: string; title: string; desc: string; onClick: () => void }) {
  return (
    <div className="txrow" onClick={onClick}>
      <span style={{ fontSize: "1.6rem" }}>{icon}</span>
      <div className="grow">
        <div style={{ fontWeight: 700 }}>{title}</div>
        <div className="muted">{desc}</div>
      </div>
      <span className="muted" style={{ fontSize: "1.2rem" }}>›</span>
    </div>
  );
}

export default function SettingsScreen() {
  const { go, toast } = useApp();
  const [nombre, setNombre] = useState("");
  const [conAjustes, setConAjustes] = useState(false);
  const [abrirCero, setAbrirCero] = useState(false);
  const [video, setVideo] = useState(false);
  const [legal, setLegal] = useState<string | null>(null);
  const archivo = useRef<HTMLInputElement>(null);

  useEffect(() => {
    repo.getOwnerName().then(setNombre);
  }, []);

  async function guardarNombre() {
    await repo.setOwnerName(nombre);
    setNombre(nombre.trim());
    toast("Guardado ✔");
  }

  async function guardarRespaldo() {
    repo.download(`mis-finanzas-respaldo-${hoyISO()}.json`, JSON.stringify(await repo.exportBackup()), "application/json");
    toast("Respaldo guardado ✔");
  }

  async function cargarRespaldo(e: ChangeEvent<HTMLInputElement>) {
    const f = e.target.files?.[0];
    e.target.value = ""; // para poder elegir el mismo archivo otra vez
    if (!f) return;
    try {
      const n = await repo.importBackup(await f.text(), conAjustes);
      toast(`Respaldo cargado: ${n.transactions} movimientos`);
    } catch {
      toast("No se pudo leer el respaldo");
    }
  }

  async function empezarDeCero(conservarAprendido: boolean) {
    const n = await repo.resetAll(conservarAprendido);
    setAbrirCero(false);
    toast(`Listo: ${n} movimientos borrados 🗑`);
  }

  return (
    <div className="screen">
      <h1 className="title">Ajustes</h1>
      <Card title="🎬 Video tutorial">
        <p className="muted" style={{ marginTop: 0 }}>2 minutos: cómo configurar alertas, colores, registrar y guardar respaldos (se ve la app de Android; en iPhone/PC las opciones son las mismas).</p>
        <button className="btn btn-primary" onClick={() => setVideo(true)}>Ver video</button>
      </Card>
      {video && (
        <Sheet onClose={() => setVideo(false)}>
          <video src="/tutorial.mp4" controls autoPlay playsInline style={{ width: "100%", maxHeight: "80dvh", borderRadius: 16, background: "#000" }} />
          <button className="btn" style={{ marginTop: 10, width: "100%" }} onClick={() => setVideo(false)}>Cerrar</button>
        </Sheet>
      )}

      <Card title="Personalizar">
        <LinkRow icon="🔔" title="Reglas de registro" desc="Bancos, monto mínimo y si registrar solo lo conocido" onClick={() => go("ALERTS")} />
        <LinkRow icon="🎨" title="Interfaz y menú" desc="Tema, color, pestañas, pantalla de inicio, modo privado…" onClick={() => go("UI")} />
      </Card>

      <Card title="Registro automático en iPhone">
        <div className="muted">Con un Atajo de iPhone, los SMS de tu banco abren esta app listos para registrar.</div>
        <div style={{ marginTop: 10 }}>
          <button className="btn btn-primary" onClick={() => go("SHORTCUT")}>Ver cómo configurarlo</button>
        </div>
      </Card>

      <Card title="Tu nombre">
        <label className="field">Tu nombre completo (como sale en el banco)
          <input
            className="input" placeholder="Ej: Ana María Pérez" value={nombre}
            onChange={(e) => setNombre(e.target.value.slice(0, 60))}
          />
        </label>
        <div className="muted" style={{ marginTop: 6 }}>Sirve para reconocer transferencias entre tus propias cuentas.</div>
        <div style={{ marginTop: 10 }}>
          <button className="btn btn-primary" onClick={guardarNombre}>Guardar nombre</button>
        </div>
      </Card>

      <Card title="Respaldo y exportar">
        <div className="muted">
          Tus datos viven SOLO en este dispositivo (nada se sube a internet). Guarda un respaldo de vez en cuando,
          por ejemplo en iCloud o Drive. El archivo también sirve para pasar tus datos a la app de Android y al revés.
        </div>
        <div className="wrap" style={{ marginTop: 12 }}>
          <button className="btn btn-primary" onClick={guardarRespaldo}>Guardar respaldo</button>
          <button className="btn" onClick={() => archivo.current?.click()}>Cargar respaldo</button>
          <button
            className="btn"
            onClick={async () => repo.download("mis-finanzas.csv", await repo.exportCsv(), "text/csv;charset=utf-8")}
          >
            Exportar a Excel (CSV)
          </button>
        </div>
        <input ref={archivo} type="file" accept="application/json,.json" hidden onChange={cargarRespaldo} />
        <Switch
          checked={conAjustes} onChange={setConAjustes}
          label="Al cargar, traer también la configuración"
        />
      </Card>

      <Card title="Términos, privacidad y licencia">
        <div className="row" style={{ gap: 8, flexWrap: "wrap" }}>
          {TEXTOS_LEGALES.map((t) => (
            <button key={t.id} className={`btn ${legal === t.id ? "btn-primary" : ""}`} onClick={() => setLegal(legal === t.id ? null : t.id)}>
              {t.titulo}
            </button>
          ))}
        </div>
        {legal && (
          <div style={{ marginTop: 12 }}>
            <Markdown texto={TEXTOS_LEGALES.find((t) => t.id === legal)!.texto} />
          </div>
        )}
      </Card>

      <Card title="Empezar de cero">
        <div className="muted">Borra todos los movimientos de este dispositivo. Guarda un respaldo antes.</div>
        <div style={{ marginTop: 10 }}>
          <button className="btn btn-danger" onClick={() => setAbrirCero(true)}>Empezar de cero…</button>
        </div>
      </Card>

      <div className="muted" style={{ textAlign: "center" }}>Mis Finanzas web · tus datos no salen de tu dispositivo.</div>

      {abrirCero && (
        <Sheet onClose={() => setAbrirCero(false)}>
          <div className="row">
            <h2 className="grow" style={{ margin: 0, fontSize: "1.2rem" }}>¿Empezar de cero?</h2>
            <button className="btn-text" onClick={() => setAbrirCero(false)}>✕</button>
          </div>
          <div className="muted" style={{ marginTop: 6 }}>
            Se borran todos los movimientos guardados en este dispositivo y no se puede deshacer. Elige qué quieres conservar:
          </div>
          <div style={{ display: "flex", flexDirection: "column", gap: 10, marginTop: 12 }}>
            <div className="row" style={{ alignItems: "center", border: "1px solid var(--border)", borderRadius: 14, padding: 10 }}>
              <span style={{ fontSize: "1.6rem" }}>🧠</span>
              <div className="grow">
                <div style={{ fontWeight: 700 }}>Conservar lo aprendido</div>
                <div className="muted">Borra los movimientos, pero deja tus categorías, conceptos y lo que la app ya aprendió de ti.</div>
              </div>
              <button className="btn" onClick={() => empezarDeCero(true)}>Conservar</button>
            </div>
            <div className="row" style={{ alignItems: "center", border: "1px solid var(--border)", borderRadius: 14, padding: 10 }}>
              <span style={{ fontSize: "1.6rem" }}>🗑</span>
              <div className="grow">
                <div style={{ fontWeight: 700 }}>Borrar todo</div>
                <div className="muted">Borra también categorías, conceptos y lo aprendido. Vuelve a empezar de cero.</div>
              </div>
              <button className="btn btn-danger" onClick={() => empezarDeCero(false)}>Borrar todo</button>
            </div>
            <button className="btn btn-primary" onClick={() => setAbrirCero(false)}>Cancelar</button>
          </div>
        </Sheet>
      )}
    </div>
  );
}
