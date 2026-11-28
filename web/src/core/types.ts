// Mismos modelos que la app Android (ver CONTRATO-API.md y FORMATO-RESPALDO.md).
export type TxType = "EXPENSE" | "INCOME" | "TRANSFER";
export type TxStatus = "PENDING" | "CONFIRMED" | "SKIPPED";
export type TxSource = "NOTIFICATION" | "SMS" | "EMAIL" | "MANUAL" | "WEB";

export interface Category {
  id: string;
  name: string;
  icon: string;
  color: string;
  kind: TxType;
  budget: number | null;
  sort: number;
  archived: boolean;
  deleted: boolean;
  updatedAt: number;
}

export interface Concept {
  id: string;
  categoryId: string;
  name: string;
  sort: number;
  deleted: boolean;
  updatedAt: number;
}

export interface Transaction {
  id: string;
  amount: number;
  type: TxType;
  bank: string;
  categoryId: string | null;
  conceptId: string | null;
  merchant: string | null;
  note: string | null;
  occurredAt: number;
  status: TxStatus;
  source: TxSource;
  raw: string | null;
  deleted: boolean;
  updatedAt: number;
}

export interface Rule {
  key: string;
  categoryId: string;
  conceptId: string | null;
  updatedAt: number;
}

export type AlertMode = "ASK" | "AUTO_KNOWN" | "AUTO_ALL" | "SILENT";
export type BelowMin = "SILENT" | "IGNORE" | "AUTO";

/** Igual que AlertSettings de Android (en la web solo aplican modo, bancos y monto mínimo). */
export interface AlertSettings {
  enabledBanks: string[];
  notifyExpense: boolean;
  notifyIncome: boolean;
  notifyTransfer: boolean;
  mode: AlertMode;
  notifyAutoRegistered: boolean;
  minAmount: number;
  belowMinAction: BelowMin;
  quietEnabled: boolean;
  quietFrom: number;
  quietTo: number;
  popup: boolean;
  hideOnLockScreen: boolean;
  showConfirmButton: boolean;
  showPickButton: boolean;
  showSkipButton: boolean;
  includeOriginal: boolean;
  dailyReminder: boolean;
  reminderHour: number;
}

export type TabId = "HOME" | "MOVES" | "REVIEW" | "CATEGORIES" | "SETTINGS";
export type HomeSection = "SUMMARY" | "ALERTS" | "CATEGORIES" | "BANKS" | "RECENT";

export interface UiSettings {
  tabs: TabId[];
  startTab: TabId;
  showTabLabels: boolean;
  theme: "SYSTEM" | "LIGHT" | "DARK";
  accent: string;
  homeSections: HomeSection[];
  hideAmounts: boolean;
  compact: boolean;
  showFab: boolean;
}

export interface BackupFile {
  app: "mis-finanzas";
  version: number;
  exportedAt: number;
  categories: Category[];
  concepts: Concept[];
  transactions: Transaction[];
  rules: Rule[];
  ownerName?: string | null;
  alerts?: Partial<AlertSettings> | null;
  ui?: Partial<UiSettings> | null;
}
