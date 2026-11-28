// Colombia no tiene horario de verano: siempre UTC-5.
export const TZ_OFFSET_MS = 5 * 3600 * 1000;

const cop = new Intl.NumberFormat("es-CO", { style: "currency", currency: "COP", maximumFractionDigits: 0 });
export const money = (n: number) => cop.format(n);

/** "2026-10" -> [inicio, fin) en ms, hora de Colombia. */
export function monthRange(month: string): [number, number] {
  const [y, m] = month.split("-").map(Number);
  return [Date.UTC(y, m - 1, 1) + TZ_OFFSET_MS, Date.UTC(y, m, 1) + TZ_OFFSET_MS];
}

export function currentMonth(now = Date.now()): string {
  const d = new Date(now - TZ_OFFSET_MS);
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
}

export function shiftMonth(month: string, delta: number): string {
  const [y, m] = month.split("-").map(Number);
  const d = new Date(Date.UTC(y, m - 1 + delta, 1));
  return `${d.getUTCFullYear()}-${String(d.getUTCMonth() + 1).padStart(2, "0")}`;
}

const MONTHS = ["enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"];
export function monthLabel(month: string): string {
  const [y, m] = month.split("-").map(Number);
  return `${MONTHS[m - 1]} ${y}`;
}

/** Fecha/hora local de Colombia "2026-10-03 14:22". */
export function localDateTime(ms: number): string {
  const d = new Date(ms - TZ_OFFSET_MS);
  const p = (n: number) => String(n).padStart(2, "0");
  return `${d.getUTCFullYear()}-${p(d.getUTCMonth() + 1)}-${p(d.getUTCDate())} ${p(d.getUTCHours())}:${p(d.getUTCMinutes())}`;
}

/** Para <input type="datetime-local"> y de vuelta, en hora de Colombia. */
export function toLocalInput(ms: number): string {
  return localDateTime(ms).replace(" ", "T");
}
export function fromLocalInput(v: string): number {
  const [d, t = "00:00"] = v.split("T");
  const [y, mo, da] = d.split("-").map(Number);
  const [h, mi] = t.split(":").map(Number);
  return Date.UTC(y, mo - 1, da, h, mi) + TZ_OFFSET_MS;
}

export const MONTH_RE = /^\d{4}-(0[1-9]|1[0-2])$/;
