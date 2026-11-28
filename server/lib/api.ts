// Cliente fetch del panel: JSON, manejo de errores y redirección a /login si expira la sesión.
export async function api<T>(path: string, init?: { method?: string; body?: unknown }): Promise<T> {
  const r = await fetch(path, {
    method: init?.method ?? "GET",
    headers: init?.body !== undefined ? { "Content-Type": "application/json" } : undefined,
    body: init?.body !== undefined ? JSON.stringify(init.body) : undefined,
    cache: "no-store",
  });
  if (r.status === 401) {
    window.location.href = "/login";
    throw new Error("Sesión expirada");
  }
  const j = (await r.json().catch(() => ({}))) as { message?: string };
  if (!r.ok) throw new Error(j.message || `Error ${r.status}`);
  return j as T;
}
