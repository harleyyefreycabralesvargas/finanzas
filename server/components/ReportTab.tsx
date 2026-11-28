"use client";

import { useEffect, useState } from "react";
import { api } from "@/lib/api";
import { currentMonth, monthLabel, shiftMonth } from "@/lib/money";
import type { TabProps } from "./Dashboard";
import { ErrorBox, Loading, MonthPicker } from "./ui";

interface ReportStatus {
  configured: boolean;
  hasApiKey: boolean;
  email: string | null;
  from: string;
  lastSent: { month: string; at: number } | null;
}

export default function ReportTab(_: TabProps) {
  const [status, setStatus] = useState<ReportStatus | null>(null);
  const [error, setError] = useState("");
  const [month, setMonth] = useState(() => shiftMonth(currentMonth(), -1));
  const [busy, setBusy] = useState(false);
  const [result, setResult] = useState("");

  useEffect(() => {
    api<ReportStatus>("/api/admin/report")
      .then(setStatus)
      .catch((e) => setError((e as Error).message));
  }, []);

  async function send() {
    setBusy(true);
    setError("");
    setResult("");
    try {
      const r = await api<{ to: string; month: string }>("/api/admin/report", { method: "POST", body: { month } });
      setResult(`Reporte de ${monthLabel(r.month)} enviado a ${r.to}. Revisa tu bandeja (y la carpeta de spam).`);
    } catch (e) {
      setError((e as Error).message);
    }
    setBusy(false);
  }

  return (
    <div className="space-y-4 max-w-3xl">
      <div>
        <h2 className="text-xl font-semibold">Reporte mensual por correo</h2>
        <p className="text-sm text-slate-400 mt-1">
          El día 1 de cada mes a las 8:00 a.&nbsp;m. (hora Colombia) recibes un correo con el resumen del mes anterior.
        </p>
      </div>

      <section className="card p-4 sm:p-5 space-y-2 text-sm text-slate-300">
        <h3 className="font-semibold text-slate-100">¿Qué incluye?</h3>
        <ul className="list-disc pl-5 space-y-1">
          <li>Ingresos, gastos y balance del mes, comparados con el mes anterior.</li>
          <li>Gastos por categoría y concepto, con el avance de cada presupuesto y alertas si te pasaste.</li>
          <li>Totales por banco y los 10 gastos más grandes.</li>
          <li>Cuántos movimientos tienes pendientes por revisar.</li>
          <li>Histórico completo: todos los meses desde tu primer movimiento y los totales acumulados.</li>
          <li>Adjuntos CSV: movimientos del mes y el histórico completo (se abren en Excel).</li>
        </ul>
      </section>

      <section className="card p-4 sm:p-5 space-y-3">
        <h3 className="font-semibold">Configuración</h3>
        {!status ? (
          !error && <Loading />
        ) : (
          <div className="space-y-2 text-sm">
            <Row ok={status.hasApiKey} label="RESEND_API_KEY" value={status.hasApiKey ? "Configurada" : "Falta"} />
            <Row ok={!!status.email} label="REPORT_EMAIL" value={status.email ?? "Falta"} />
            <Row ok label="Remitente" value={status.from} />
            <p className="text-slate-400">
              Último envío automático:{" "}
              {status.lastSent
                ? `${monthLabel(status.lastSent.month)} (enviado el ${new Date(status.lastSent.at).toLocaleString("es-CO", { timeZone: "America/Bogota" })})`
                : "todavía ninguno"}
            </p>
            {!status.configured && (
              <p className="rounded-xl border border-amber-400/30 bg-amber-500/10 px-3 py-2 text-amber-200">
                Para activar el reporte, crea una API key gratis en resend.com y agrega <code>RESEND_API_KEY</code> y{" "}
                <code>REPORT_EMAIL</code> en las variables de entorno de Vercel. Con el remitente de prueba de Resend solo puedes
                enviar al correo con el que creaste la cuenta.
              </p>
            )}
          </div>
        )}
      </section>

      <section className="card p-4 sm:p-5 space-y-3">
        <h3 className="font-semibold">Enviar reporte de prueba</h3>
        <p className="text-sm text-slate-400">No afecta el envío automático.</p>
        <div className="flex flex-wrap items-center gap-2">
          <MonthPicker month={month} onChange={setMonth} />
          <button className="btn btn-primary" onClick={send} disabled={busy || (status !== null && !status.configured)}>
            {busy ? "Enviando…" : "Enviar reporte de prueba"}
          </button>
        </div>
        {result && <p className="text-sm text-emerald-300">{result}</p>}
        <ErrorBox msg={error} />
      </section>
    </div>
  );
}

function Row({ ok, label, value }: { ok: boolean; label: string; value: string }) {
  return (
    <div className="flex items-center gap-2">
      <span className={ok ? "text-emerald-400" : "text-rose-400"}>{ok ? "✓" : "✕"}</span>
      <code className="text-slate-400">{label}</code>
      <span className="text-slate-200 truncate">{value}</span>
    </div>
  );
}
