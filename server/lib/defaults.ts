import type { TxType } from "./types";

// Mismos ids y datos que la app Android (DefaultCategories.kt). updatedAt=0 para que cualquier edición gane.
export const DEFAULT_CATEGORIES: { id: string; name: string; icon: string; color: string; kind: TxType }[] = [
  { id: "c-mercado", name: "Mercado", icon: "🛒", color: "#22C55E", kind: "EXPENSE" },
  { id: "c-comida", name: "Comida y restaurantes", icon: "🍔", color: "#F97316", kind: "EXPENSE" },
  { id: "c-transporte", name: "Transporte", icon: "🚗", color: "#3B82F6", kind: "EXPENSE" },
  { id: "c-hogar", name: "Hogar y arriendo", icon: "🏠", color: "#A855F7", kind: "EXPENSE" },
  { id: "c-servicios", name: "Servicios públicos", icon: "💡", color: "#EAB308", kind: "EXPENSE" },
  { id: "c-celular", name: "Celular e internet", icon: "📱", color: "#06B6D4", kind: "EXPENSE" },
  { id: "c-salud", name: "Salud", icon: "💊", color: "#EF4444", kind: "EXPENSE" },
  { id: "c-entretenimiento", name: "Entretenimiento", icon: "🎬", color: "#EC4899", kind: "EXPENSE" },
  { id: "c-suscripciones", name: "Suscripciones", icon: "🔁", color: "#8B5CF6", kind: "EXPENSE" },
  { id: "c-personal", name: "Ropa y cuidado personal", icon: "👕", color: "#14B8A6", kind: "EXPENSE" },
  { id: "c-educacion", name: "Educación", icon: "📚", color: "#0EA5E9", kind: "EXPENSE" },
  { id: "c-deudas", name: "Deudas y créditos", icon: "💳", color: "#DC2626", kind: "EXPENSE" },
  { id: "c-familia", name: "Familia", icon: "👪", color: "#F59E0B", kind: "EXPENSE" },
  { id: "c-otros-gasto", name: "Otros gastos", icon: "📦", color: "#94A3B8", kind: "EXPENSE" },
  { id: "c-salario", name: "Salario", icon: "💼", color: "#10B981", kind: "INCOME" },
  { id: "c-ingreso-extra", name: "Ingresos extra", icon: "💰", color: "#84CC16", kind: "INCOME" },
  { id: "c-otros-ingreso", name: "Otros ingresos", icon: "📥", color: "#64748B", kind: "INCOME" },
  { id: "c-entre-cuentas", name: "Entre mis cuentas", icon: "🔄", color: "#6366F1", kind: "TRANSFER" },
];
