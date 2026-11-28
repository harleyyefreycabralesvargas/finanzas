// Formatos en hora de Colombia (UTC-5 fijo).
const OFFSET = 5 * 3600 * 1000;
const num = new Intl.NumberFormat("es-CO", { maximumFractionDigits: 0 });

/** Modo privado (se fija desde App según la configuración). */
export const privacy = { mask: false };

export const moneyRaw = (v: number) => "$" + num.format(v);
export const money = (v: number) => (privacy.mask ? "$ •••••" : moneyRaw(v));
export const parseInput = (s: string): number | null => {
  const d = s.replace(/\D/g, "");
  return d ? Number(d) : null;
};

const local = (ms: number) => new Date(ms - OFFSET);
const MONTHS = ["Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"];
const MONTHS_SHORT = ["ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic"];
const DAYS = ["Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado"];

export function time(ms: number): string {
  const d = local(ms);
  const h = d.getUTCHours();
  return `${h % 12 || 12}:${String(d.getUTCMinutes()).padStart(2, "0")} ${h < 12 ? "a. m." : "p. m."}`;
}
export function dateTime(ms: number): string {
  const d = local(ms);
  return `${d.getUTCDate()} ${MONTHS_SHORT[d.getUTCMonth()]} ${d.getUTCFullYear()}, ${time(ms)}`;
}
export const dayKey = (ms: number) => Math.floor((ms - OFFSET) / 86_400_000);
export function dayHeader(ms: number): string {
  const today = dayKey(Date.now());
  const k = dayKey(ms);
  if (k === today) return "Hoy";
  if (k === today - 1) return "Ayer";
  const d = local(ms);
  return `${DAYS[d.getUTCDay()]} ${d.getUTCDate()} de ${MONTHS[d.getUTCMonth()].toLowerCase()}`;
}

/** Mes como "2026-10". */
export interface Month { year: number; month: number }
export function currentMonth(): Month {
  const d = local(Date.now());
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1 };
}
export const monthStart = (m: Month) => Date.UTC(m.year, m.month - 1, 1) + OFFSET;
export const monthEnd = (m: Month) => Date.UTC(m.year, m.month, 1) + OFFSET;
export function shiftMonth(m: Month, delta: number): Month {
  const d = new Date(Date.UTC(m.year, m.month - 1 + delta, 1));
  return { year: d.getUTCFullYear(), month: d.getUTCMonth() + 1 };
}
export const monthLabel = (m: Month) => `${MONTHS[m.month - 1]} ${m.year}`;
export const sameMonth = (a: Month, b: Month) => a.year === b.year && a.month === b.month;

/** Para <input type="datetime-local"> en hora de Colombia. */
export function toLocalInput(ms: number): string {
  return local(ms).toISOString().slice(0, 16);
}
export function fromLocalInput(v: string): number {
  return new Date(v + ":00Z").getTime() + OFFSET;
}
