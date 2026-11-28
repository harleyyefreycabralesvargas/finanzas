import { z } from "zod";

// Validación de lo que envía el panel web.
const kind = z.enum(["EXPENSE", "INCOME", "TRANSFER"]);
const text = (max: number) =>
  z
    .string()
    .max(max)
    .nullable()
    .transform((s) => (s === null || s.trim() === "" ? null : s.trim()));

export const TxPatch = z.object({
  amount: z.number().int().nonnegative().max(1e13).optional(),
  type: kind.optional(),
  bank: z.string().min(1).max(32).optional(),
  categoryId: z.string().min(1).max(64).nullable().optional(),
  conceptId: z.string().min(1).max(64).nullable().optional(),
  merchant: text(120).optional(),
  note: text(500).optional(),
  occurredAt: z.number().int().nonnegative().optional(),
  status: z.enum(["PENDING", "CONFIRMED", "SKIPPED"]).optional(),
});

export const TxCreate = TxPatch.extend({
  amount: z.number().int().nonnegative().max(1e13),
  type: kind,
  bank: z.string().min(1).max(32),
});

export const CatPatch = z.object({
  name: z.string().trim().min(1).max(60).optional(),
  icon: z.string().min(1).max(16).optional(),
  color: z
    .string()
    .regex(/^#[0-9a-fA-F]{6}$/)
    .optional(),
  kind: kind.optional(),
  budget: z.number().int().nonnegative().max(1e13).nullable().optional(),
  sort: z.number().int().optional(),
  archived: z.boolean().optional(),
});

export const CatCreate = CatPatch.extend({
  name: z.string().trim().min(1).max(60),
  kind,
});

export const ConceptPatch = z.object({
  name: z.string().trim().min(1).max(60).optional(),
  categoryId: z.string().min(1).max(64).optional(),
  sort: z.number().int().optional(),
});

export const ConceptCreate = ConceptPatch.extend({
  name: z.string().trim().min(1).max(60),
  categoryId: z.string().min(1).max(64),
});

/** updatedAt que siempre gana frente a la versión guardada (por si el reloj del celular va adelantado). */
export const nextUpdatedAt = (prev: number) => Math.max(Date.now(), prev + 1);

export function firstIssue(e: z.ZodError): string {
  const i = e.issues[0];
  return i ? `${i.path.join(".") || "datos"}: ${i.message}` : "Datos inválidos";
}
