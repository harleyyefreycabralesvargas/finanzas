import { describe, expect, it } from "vitest";
import { caretFor, formatThousands } from "./MoneyInput";

describe("campo de monto", () => {
  it("formatea con puntos de miles", () => {
    expect(formatThousands(0)).toBe("");
    expect(formatThousands(1500)).toBe("1.500");
    expect(formatThousands(1234567)).toBe("1.234.567");
  });

  it("escribiendo al final el cursor queda al final (el bug reportado)", () => {
    expect(caretFor("1.500", 0)).toBe(5);
    expect(caretFor("15.000", 0)).toBe(6);
  });

  it("editando en el medio el cursor conserva los dígitos de la derecha", () => {
    // "1.234.567" con 3 dígitos a la derecha => justo antes de "567"
    expect(caretFor("1.234.567", 3)).toBe(6);
    expect(caretFor("1.234.567", 6)).toBe(2);
    expect(caretFor("1.234.567", 7)).toBe(0);
  });
});
