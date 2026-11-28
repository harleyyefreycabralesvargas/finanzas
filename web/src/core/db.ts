// Base de datos LOCAL del navegador (IndexedDB). Nada sale del dispositivo.
import Dexie, { liveQuery, type Table } from "dexie";
import { useEffect, useState } from "react";
import type { Category, Concept, Rule, Transaction } from "./types";

interface Kv { key: string; value: unknown }
export interface LogEntry { id?: number; at: number; text: string; result: "OK" | "DUPLICATE" | "IGNORED" }

class FinDb extends Dexie {
  categories!: Table<Category, string>;
  concepts!: Table<Concept, string>;
  transactions!: Table<Transaction, string>;
  rules!: Table<Rule, string>;
  kv!: Table<Kv, string>;
  log!: Table<LogEntry, number>;

  constructor() {
    super("mis-finanzas");
    this.version(1).stores({
      categories: "id, kind, deleted",
      concepts: "id, categoryId, deleted",
      transactions: "id, occurredAt, status, deleted, bank, categoryId",
      rules: "key",
      kv: "key",
      log: "++id, at",
    });
  }
}

export const db = new FinDb();

/** Hook: resultado vivo de una consulta (se actualiza solo cuando cambian los datos). */
export function useLive<T>(query: () => Promise<T> | T, deps: unknown[], initial: T): T {
  const [v, setV] = useState<T>(initial);
  useEffect(() => {
    const sub = liveQuery(query).subscribe({ next: (x) => setV(x), error: (e) => console.error(e) });
    return () => sub.unsubscribe();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return v;
}

export async function kvGet<T>(key: string, fallback: T): Promise<T> {
  const r = await db.kv.get(key);
  return r ? ({ ...(fallback as object), ...(r.value as object) } as T) : fallback;
}
export async function kvGetRaw<T>(key: string): Promise<T | undefined> {
  return (await db.kv.get(key))?.value as T | undefined;
}
export const kvSet = (key: string, value: unknown) => db.kv.put({ key, value });

/** Pide al navegador que no borre los datos (importante en iPhone). */
export async function requestPersistence(): Promise<boolean> {
  try {
    if (navigator.storage?.persist) return await navigator.storage.persist();
  } catch { /* ignorar */ }
  return false;
}
