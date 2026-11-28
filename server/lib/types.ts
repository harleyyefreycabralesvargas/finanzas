export type TxType = "EXPENSE" | "INCOME" | "TRANSFER";
export type TxStatus = "PENDING" | "CONFIRMED" | "SKIPPED";
export type TxSource = "NOTIFICATION" | "SMS" | "MANUAL" | "WEB";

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
  conceptId: string | null;
  amount: number;
  type: TxType;
  bank: string;
  categoryId: string | null;
  merchant: string | null;
  note: string | null;
  occurredAt: number;
  status: TxStatus;
  source: TxSource;
  raw: string | null;
  deleted: boolean;
  updatedAt: number;
}

export const BANKS: { code: string; name: string; color: string }[] = [
  { code: "NEQUI", name: "Nequi", color: "#DA0081" },
  { code: "BANCOLOMBIA", name: "Bancolombia", color: "#FDDA24" },
  { code: "DAVIPLATA", name: "Daviplata", color: "#E30613" },
  { code: "DAVIVIENDA", name: "Davivienda", color: "#B3001B" },
  { code: "NU", name: "Nu", color: "#820AD1" },
  { code: "LULO", name: "Lulo Bank", color: "#C8F31D" },
  { code: "BOGOTA", name: "Banco de Bogotá", color: "#3B82F6" },
  { code: "EFECTIVO", name: "Efectivo", color: "#22C55E" },
  { code: "OTRO", name: "Otro", color: "#94A3B8" },
];

export const bankName = (code: string) => BANKS.find((b) => b.code === code)?.name ?? code;
export const bankColor = (code: string) => BANKS.find((b) => b.code === code)?.color ?? "#94A3B8";

export const TYPE_LABEL: Record<TxType, string> = { EXPENSE: "Gasto", INCOME: "Ingreso", TRANSFER: "Entre mis cuentas" };

export interface CategoryTotal {
  id: string | null;
  name: string;
  icon: string;
  color: string;
  kind: TxType;
  total: number;
  budget: number | null;
  count: number;
  /** Desglose por concepto (solo conceptos con movimientos; "Sin concepto" con id null). */
  concepts: ConceptTotal[];
}

export interface ConceptTotal {
  id: string | null;
  name: string;
  total: number;
  count: number;
}

export interface MonthSummary {
  month: string;
  income: number;
  expense: number;
  transfer: number;
  pending: number;
  byCategory: CategoryTotal[];
  byBank: { bank: string; expense: number; income: number }[];
  daily: { day: number; expense: number; income: number }[];
  months: { month: string; income: number; expense: number }[];
  top: Transaction[];
}
