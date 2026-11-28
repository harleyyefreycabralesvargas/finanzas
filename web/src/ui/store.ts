// Datos vivos compartidos por las pantallas (todo sale de IndexedDB local).
import { createContext, useContext } from "react";
import type { Month } from "../core/fmt";
import type { AlertSettings, Category, Concept, Transaction, UiSettings } from "../core/types";

export interface AppData {
  month: Month;
  setMonth: (m: Month) => void;
  /** Movimientos del mes elegido (sin borrados ni omitidos), recientes primero. */
  monthTx: Transaction[];
  pending: Transaction[];
  categories: Category[];
  concepts: Concept[];
  ui: UiSettings;
  setUi: (u: UiSettings) => void;
  alerts: AlertSettings;
  setAlerts: (a: AlertSettings) => void;
  /** Abre el editor de un movimiento (o uno nuevo). */
  openTx: (t: Transaction, isNew?: boolean) => void;
  /** Ir a otra pestaña o subpantalla ("ALERTS" | "UI" | "SHORTCUT"). */
  go: (where: string) => void;
  toast: (msg: string) => void;
}

export const AppCtx = createContext<AppData>(null as unknown as AppData);
export const useApp = () => useContext(AppCtx);

export const byId = <T extends { id: string }>(list: T[]) => new Map(list.map((x) => [x.id, x]));
