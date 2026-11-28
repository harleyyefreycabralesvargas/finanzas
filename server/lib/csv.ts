import { localDateTime } from "./money";
import { bankName, TYPE_LABEL, type Category, type Concept, type Transaction, type TxSource } from "./types";

const SOURCE_LABEL: Record<TxSource, string> = {
  NOTIFICATION: "Notificación",
  SMS: "SMS",
  MANUAL: "Manual (app)",
  WEB: "Panel web",
};

function cell(v: string | number | null | undefined): string {
  if (v === null || v === undefined) return "";
  const s = String(v);
  return /[";\r\n]/.test(s) || /^\s|\s$/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
}

/** CSV para Excel en español: UTF-8 con BOM, separador ";". Monto en pesos enteros. */
export function buildCsv(
  txs: Transaction[],
  categories: Map<string, Category>,
  concepts: Map<string, Concept>,
): string {
  const lines = [["Fecha", "Tipo", "Monto", "Banco", "Categoría", "Concepto", "Comercio", "Nota", "Origen"].join(";")];
  for (const t of txs) {
    const c = t.categoryId ? categories.get(t.categoryId) : undefined;
    const co = t.conceptId ? concepts.get(t.conceptId) : undefined;
    lines.push(
      [
        localDateTime(t.occurredAt),
        TYPE_LABEL[t.type],
        t.amount,
        bankName(t.bank),
        c ? c.name : "Sin categoría",
        co?.name ?? "",
        t.merchant,
        t.note,
        SOURCE_LABEL[t.source] ?? t.source,
      ]
        .map(cell)
        .join(";"),
    );
  }
  return "﻿" + lines.join("\r\n") + "\r\n";
}
