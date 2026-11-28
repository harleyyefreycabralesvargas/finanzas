import type { AlertSettings, Category, HomeSection, TabId, TxType, UiSettings } from "./types";

// Mismos ids que Android (Defaults.kt) y el servidor (lib/defaults.ts).
const c = (id: string, name: string, icon: string, color: string, kind: TxType, sort: number): Category => ({
  id, name, icon, color, kind, budget: null, sort, archived: false, deleted: false, updatedAt: 0,
});

export const DEFAULT_CATEGORIES: Category[] = [
  c("c-mercado", "Mercado", "🛒", "#22C55E", "EXPENSE", 0),
  c("c-comida", "Comida y restaurantes", "🍔", "#F97316", "EXPENSE", 1),
  c("c-transporte", "Transporte", "🚗", "#3B82F6", "EXPENSE", 2),
  c("c-hogar", "Hogar y arriendo", "🏠", "#A855F7", "EXPENSE", 3),
  c("c-servicios", "Servicios públicos", "💡", "#EAB308", "EXPENSE", 4),
  c("c-celular", "Celular e internet", "📱", "#06B6D4", "EXPENSE", 5),
  c("c-salud", "Salud", "💊", "#EF4444", "EXPENSE", 6),
  c("c-entretenimiento", "Entretenimiento", "🎬", "#EC4899", "EXPENSE", 7),
  c("c-suscripciones", "Suscripciones", "🔁", "#8B5CF6", "EXPENSE", 8),
  c("c-personal", "Ropa y cuidado personal", "👕", "#14B8A6", "EXPENSE", 9),
  c("c-educacion", "Educación", "📚", "#0EA5E9", "EXPENSE", 10),
  c("c-deudas", "Deudas y créditos", "💳", "#DC2626", "EXPENSE", 11),
  c("c-familia", "Familia", "👪", "#F59E0B", "EXPENSE", 12),
  c("c-otros-gasto", "Otros gastos", "📦", "#94A3B8", "EXPENSE", 13),
  c("c-salario", "Salario", "💼", "#10B981", "INCOME", 14),
  c("c-ingreso-extra", "Ingresos extra", "💰", "#84CC16", "INCOME", 15),
  c("c-otros-ingreso", "Otros ingresos", "📥", "#64748B", "INCOME", 16),
  c("c-entre-cuentas", "Entre mis cuentas", "🔄", "#6366F1", "TRANSFER", 17),
];

export const OWN_TRANSFER = "c-entre-cuentas";
export const OTHER_EXPENSE = "c-otros-gasto";
export const OTHER_INCOME = "c-otros-ingreso";

export const COLORS = [
  "#22C55E", "#F97316", "#3B82F6", "#A855F7", "#EAB308", "#06B6D4", "#EF4444", "#EC4899",
  "#8B5CF6", "#14B8A6", "#0EA5E9", "#DC2626", "#F59E0B", "#84CC16", "#6366F1", "#94A3B8",
];
export const ICONS = [
  "🛒", "🍔", "☕", "🍺", "🚗", "🛵", "⛽", "🚌", "🏠", "💡", "📱", "💊", "🏥", "🎬", "🎮", "🎁",
  "👕", "💇", "📚", "💳", "👪", "🐶", "✈️", "🏋️", "💼", "💰", "📈", "🧾", "🔧", "⛪", "❤️", "📦",
];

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

export const TABS: { id: TabId; label: string; icon: string }[] = [
  { id: "HOME", label: "Inicio", icon: "🏠" },
  { id: "MOVES", label: "Movimientos", icon: "📋" },
  { id: "REVIEW", label: "Revisar", icon: "🔔" },
  { id: "CATEGORIES", label: "Categorías", icon: "⭐" },
  { id: "SETTINGS", label: "Ajustes", icon: "⚙️" },
];

export const HOME_SECTIONS: { id: HomeSection; label: string }[] = [
  { id: "SUMMARY", label: "Resumen del mes" },
  { id: "ALERTS", label: "Avisos (por revisar)" },
  { id: "CATEGORIES", label: "Gastos por categoría" },
  { id: "BANKS", label: "Por banco" },
  { id: "RECENT", label: "Últimos movimientos" },
];

export const ACCENTS: { id: string; name: string; light: string; dark: string }[] = [
  { id: "EMERALD", name: "Esmeralda", light: "#047857", dark: "#34D399" },
  { id: "INDIGO", name: "Índigo", light: "#4338CA", dark: "#A5B4FC" },
  { id: "SKY", name: "Cielo", light: "#0369A1", dark: "#7DD3FC" },
  { id: "VIOLET", name: "Violeta", light: "#6D28D9", dark: "#C4B5FD" },
  { id: "ROSE", name: "Rosa", light: "#BE123C", dark: "#FDA4AF" },
  { id: "AMBER", name: "Ámbar", light: "#B45309", dark: "#FCD34D" },
  { id: "SLATE", name: "Grafito", light: "#334155", dark: "#CBD5E1" },
];

export const DEFAULT_ALERTS: AlertSettings = {
  enabledBanks: ["NEQUI", "BANCOLOMBIA", "DAVIPLATA", "DAVIVIENDA", "NU", "LULO", "BOGOTA"],
  notifyExpense: true,
  notifyIncome: true,
  notifyTransfer: true,
  mode: "ASK",
  notifyAutoRegistered: true,
  minAmount: 0,
  belowMinAction: "SILENT",
  quietEnabled: false,
  quietFrom: 22 * 60,
  quietTo: 7 * 60,
  popup: true,
  hideOnLockScreen: false,
  showConfirmButton: true,
  showPickButton: true,
  showSkipButton: true,
  includeOriginal: true,
  dailyReminder: false,
  reminderHour: 20,
};

export const DEFAULT_UI: UiSettings = {
  tabs: ["HOME", "MOVES", "REVIEW", "CATEGORIES", "SETTINGS"],
  startTab: "HOME",
  showTabLabels: true,
  theme: "SYSTEM",
  accent: "EMERALD",
  homeSections: ["SUMMARY", "ALERTS", "CATEGORIES", "BANKS", "RECENT"],
  hideAmounts: false,
  compact: false,
  showFab: true,
};

export function effectiveTabs(ui: UiSettings): TabId[] {
  const all = TABS.map((t) => t.id);
  const t = [...new Set(ui.tabs.filter((x) => all.includes(x)))];
  if (!t.includes("SETTINGS")) t.push("SETTINGS");
  return t;
}
