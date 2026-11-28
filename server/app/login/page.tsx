"use client";

import { useState } from "react";
import { Logo } from "@/components/ui";

export default function LoginPage() {
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError("");
    try {
      const r = await fetch("/api/auth/login", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ password }),
      });
      if (r.ok) {
        window.location.href = "/";
        return;
      }
      const j = await r.json().catch(() => ({}));
      setError(j.message || "No se pudo iniciar sesión");
    } catch {
      setError("Error de red");
    }
    setBusy(false);
  }

  return (
    <main className="min-h-[100dvh] flex items-center justify-center px-4">
      <form onSubmit={submit} className="card w-full max-w-sm p-7 space-y-6">
        <div className="flex flex-col items-center text-center gap-3">
          <Logo size={56} />
          <div>
            <h1 className="text-2xl font-semibold tracking-tight">Mis Finanzas</h1>
            <p className="text-sm text-slate-400 mt-1">Tu dinero, claro y en orden</p>
          </div>
        </div>
        <div>
          <label className="label" htmlFor="pw">
            Contraseña
          </label>
          <input
            id="pw"
            type="password"
            autoFocus
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="••••••••"
            className="input"
          />
        </div>
        {error && <p className="text-sm text-rose-400 -mt-2">{error}</p>}
        <button disabled={busy || !password} className="btn btn-primary w-full py-2.5">
          {busy ? "Verificando…" : "Entrar"}
        </button>
      </form>
    </main>
  );
}
