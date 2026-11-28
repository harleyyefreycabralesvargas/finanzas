// Guía del Atajo de iPhone: cada SMS del banco abre Mis Finanzas con el mensaje listo para registrar.
import { Card } from "../ui/components";
import { useApp } from "../ui/store";

export default function ShortcutGuide({ onBack }: { onBack: () => void }) {
  const { toast } = useApp();
  const url = `${location.origin}/?texto=`;

  async function copiar() {
    await navigator.clipboard.writeText(url);
    toast("Copiado");
  }

  return (
    <div className="screen">
      <button className="btn-text" onClick={onBack}>← Volver</button>
      <h1 className="title">Automático en iPhone</h1>

      <div className="muted">
        iPhone no deja que ninguna app lea tus SMS o notificaciones. Pero con la app Atajos puedes hacer que
        cada SMS del banco abra Mis Finanzas con el mensaje listo para registrar.
      </div>

      <Card title="Paso a paso">
        {/* Sin display:flex, para que se vean los números de la lista. */}
        <ol style={{ margin: 0, paddingLeft: 20 }}>
          <li style={{ marginBottom: 10 }}>
            Abre la app <b>Atajos</b> → pestaña <b>Automatización</b> → <b>＋</b> (Nueva automatización).
          </li>
          <li style={{ marginBottom: 10 }}>
            Elige <b>Mensaje</b>. En <i>El mensaje contiene</i> escribe el nombre de tu banco (ej. <i>Bancolombia</i>).
            Puedes repetir esto para cada banco (Nequi, Davivienda…).
          </li>
          <li style={{ marginBottom: 10 }}>
            Marca <b>Ejecutar inmediatamente</b> y toca <b>Siguiente</b>.
          </li>
          <li style={{ marginBottom: 10 }}>
            Agrega la acción <b>Abrir URL</b> y pega esta dirección:
            <div className="row" style={{ marginTop: 6 }}>
              <code
                className="grow"
                style={{
                  background: "var(--surface-2)", borderRadius: 12, padding: "8px 10px",
                  fontSize: "0.85rem", wordBreak: "break-all",
                }}
              >
                {url}
              </code>
              <button className="btn" onClick={copiar}>Copiar</button>
            </div>
          </li>
          <li style={{ marginBottom: 10 }}>
            En la URL, toca el final y agrega la variable <b>Mensaje</b> (ícono de variable) para que quede
            después de <code>texto=</code>.
          </li>
          <li>
            Guarda. La próxima vez que llegue un SMS del banco, se abrirá Mis Finanzas con el movimiento listo.
          </li>
        </ol>
      </Card>

      <Card title="Si prefieres hacerlo a mano">
        <div className="muted">
          Copia el SMS (mantén presionado → Copiar), abre Mis Finanzas → Revisar →{" "}
          <b>Pegar del portapapeles</b> → <b>Leer mensaje</b>.
        </div>
      </Card>

      <Card title="Importante">
        <div className="muted">
          Agrega Mis Finanzas a tu pantalla de inicio (Safari → Compartir → Agregar a inicio) para que funcione
          como app y no se borren tus datos. Los avisos internos de apps como Nequi no se pueden leer en iPhone;
          esos regístralos a mano con el botón <b>＋</b>.
        </div>
      </Card>
    </div>
  );
}
