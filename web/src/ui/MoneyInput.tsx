// Campo de monto con puntos de miles que NO hace saltar el cursor:
// guarda cuántos dígitos había a la derecha del cursor y lo vuelve a poner ahí después de formatear.
import { useLayoutEffect, useRef, type CSSProperties } from "react";
import { moneyRaw } from "../core/fmt";

/** Posición del cursor que deja `digitsRight` dígitos a su derecha en `text`. */
export function caretFor(text: string, digitsRight: number): number {
  let pos = text.length;
  let left = digitsRight;
  while (pos > 0 && left > 0) {
    pos--;
    if (/\d/.test(text[pos])) left--;
  }
  return pos;
}

export const formatThousands = (n: number) => (n > 0 ? moneyRaw(n).slice(1) : "");

export default function MoneyInput({ value, onChange, className, style, placeholder, autoFocus }: {
  value: number;
  onChange: (n: number) => void;
  className?: string;
  style?: CSSProperties;
  placeholder?: string;
  autoFocus?: boolean;
}) {
  const ref = useRef<HTMLInputElement>(null);
  const digitsRight = useRef<number | null>(null);

  useLayoutEffect(() => {
    const el = ref.current;
    if (!el || digitsRight.current === null || document.activeElement !== el) return;
    const p = caretFor(el.value, digitsRight.current);
    el.setSelectionRange(p, p);
    digitsRight.current = null;
  });

  return (
    <input
      ref={ref}
      className={className}
      style={style}
      inputMode="numeric"
      placeholder={placeholder}
      autoFocus={autoFocus}
      value={formatThousands(value)}
      onChange={(e) => {
        const el = e.target;
        const caret = el.selectionStart ?? el.value.length;
        digitsRight.current = el.value.slice(caret).replace(/\D/g, "").length;
        onChange(Number(el.value.replace(/\D/g, "").slice(0, 12)) || 0);
      }}
    />
  );
}
