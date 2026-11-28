// Mismos casos que android/app/src/test/.../ParserTest.kt (mensajes reales).
import { describe, expect, it } from "vitest";
import { ownerTokens, parse, parseAmount } from "./parser";
import { destination } from "./predictor";

const owner = ownerTokens("NOMBRE USUARIO APELLIDO");
const p = (t: string, hint: string | null = null) => parse(t, hint, owner);

describe("lector de mensajes bancarios", () => {
  it("montos", () => {
    expect(parseAmount("2,000,000.00")).toBe(2_000_000);
    expect(parseAmount("69.002,48")).toBe(69_002);
    expect(parseAmount("20.000")).toBe(20_000);
    expect(parseAmount("15,000.00")).toBe(15_000);
    expect(parseAmount("1,250")).toBe(1_250);
    expect(parseAmount("45,50")).toBe(46);
    expect(parseAmount("15000")).toBe(15000);
  });

  it("Bancolombia transferencia", () => {
    const r = p("Bancolombia: NOMBRE, transferiste $15,000.00 a la llave @3000000005 desde tu cuenta *5953 a MARIA PEREZ el 28/09/26 a las 13:32. Con Bre-b es de una y gratis. Dudas al 018000912345.")!;
    expect(r).toMatchObject({ amount: 15_000, type: "EXPENSE", bank: "BANCOLOMBIA", merchant: "MARIA PEREZ" });
    expect(r.occurredAt).not.toBeNull();
  });

  it("Bancolombia a mi propio Nequi = entre cuentas", () => {
    const r = p("Bancolombia: NOMBRE, transferiste $150,000.00 a la llave @nequihar3005 desde tu cuenta *5953 a NOMBRE USUARIO APELLIDO el 24/09/26 a las 17:39. Con Bre-b es de una y gratis.")!;
    expect(r.type).toBe("TRANSFER");
    expect(r.amount).toBe(150_000);
  });

  it("Bancolombia QR", () => {
    const r = p("Bancolombia: NOMBRE USUARIO APELLIDO pagaste $2,000,000.00 por codigo QR desde tu cuenta *5953 a la llave 0035400571 el 02/10/2026 a las 16:56. Con codigo QR es facil y de una. Dudas al 018000912345.")!;
    expect(r).toMatchObject({ type: "EXPENSE", amount: 2_000_000, merchant: "Llave 0035400571" });
  });

  it("Nequi SMS", () => {
    expect(p("NEQUI: Pagaste 69.002,48 en ANTHROPIC* CLAUDE SUB")).toMatchObject({ bank: "NEQUI", type: "EXPENSE", amount: 69_002, merchant: "ANTHROPIC* CLAUDE SUB" });
  });

  it("Banco de Bogotá entre cuentas propias", () => {
    const r = p("Transferencia por Banca Movil $2,000,000.00 de Cta Aho #2465 de BBOGOTA a Cta Cte #2335 de BBOGOTA.Para bloquear su cta comuniquese con la servilinea")!;
    expect(r).toMatchObject({ bank: "BOGOTA", type: "TRANSFER" });
  });

  it("ingresos", () => {
    expect(p("Recibiste $50.000 de JUAN PEREZ", "NEQUI")).toMatchObject({ type: "INCOME", amount: 50_000, merchant: "JUAN PEREZ" });
    expect(p("Bancolombia: Recibiste una transferencia por $200,000.00 de MARIA LOPEZ en tu cuenta *5953 el 01/10/26 a las 09:10.")).toMatchObject({ type: "INCOME", amount: 200_000, merchant: "MARIA LOPEZ" });
  });

  it("compra con comercio", () => {
    expect(p("Compraste $45.900 en EXITO CALLE 80 con tu tarjeta *1234", "BANCOLOMBIA")).toMatchObject({ type: "EXPENSE", amount: 45_900, merchant: "EXITO CALLE 80" });
  });

  it("descarta publicidad y códigos", () => {
    expect(p("¡Deja de recargar! Te damos 45GB en Plan exclusivo por $33,675 con el 25% de dto + min ilimitados, llama ya 3000000006 Aplica TYC")).toBeNull();
    expect(p("Activaste Prepago Movistar 3X1 PRO, $20.000 20Dias 30GB +Apps(WS,FB,Nequi)+Min/SMS Ilim. Compra mas aqui: movis.co/akm1dms")).toBeNull();
    expect(p("Nu: 548860 es tu código de verificación.")).toBeNull();
    expect(p("No compartas este codigo con nadie, ni con asesores Banco de Bogota. Codigo 897447")).toBeNull();
    expect(p("No cambies de numero, cambia de operador! CLARO te da 50Gb por 38,320 durante 5 meses")).toBeNull();
  });

  it("llave de destino", () => {
    expect(destination("pagaste $2,000,000.00 por codigo QR desde tu cuenta *5953 a la llave 0035400571 el 02/10/2026", null)).toBe("LLAVE:0035400571");
    expect(destination("transferiste $15,000.00 a la llave @3000000005 desde tu cuenta *5953", "SANDY")).toBe("LLAVE:@3000000005");
    expect(destination("NEQUI: Pagaste 69.002,48 en ANTHROPIC", "ANTHROPIC")).toBeNull();
  });

  it("aviso de Nequi sin monto", () => {
    const t = "Tu plata llegó con éxito 💜. Envío exitoso, la plata ya está en el Nequi destino.✈ Recuerda que no se puede cancelar. Avísale a tu amigo que ya le llegó. ✨";
    expect(parse(t, "NEQUI", owner)).toBeNull();
    expect(parse(t, "NEQUI", owner, true)).toMatchObject({ amount: 0, type: "EXPENSE", bank: "NEQUI" });
  });

  it("formatos reales ronda 2", () => {
    expect(parse("Envío de plata exitoso. Te contamos que el envío de plata por $7.000 fue exitoso. Puedes revisar en tus movimientos el detalle del envío.", "NEQUI", owner, true))
      .toMatchObject({ amount: 7_000, type: "EXPENSE", merchant: null });
    expect(parse("Envío. ANA GOMEZ te envió $50.000, ¡lo mejor!", "NEQUI", owner, true)).toMatchObject({ type: "INCOME", amount: 50_000, merchant: "ANA GOMEZ" });
    expect(p("Tu pago por PSE fue aprobado el 2026/03/28 17:25:10 por valor de $200,000.00 Banco de Bogota, si no realizaste esta compra comunicate a la servilinea.", "BOGOTA"))
      .toMatchObject({ amount: 200_000, type: "EXPENSE" });
    expect(p("DAVIVIENDA Abono Transferencia recibida Bancomex, $99,164, Cta de Ahorros *3879,Hora 05:03,Lugar BTA PROCESOS ESP.."))
      .toMatchObject({ type: "INCOME", amount: 99_164, merchant: "Bancomex" });
    expect(parse("Nequi: Hola, acabas de realizar un pago a traves de tu app Nequi. Ya puedes verlo en tus Movimientos en la app.", "NEQUI", owner, true))
      .toMatchObject({ amount: 0, merchant: null });
  });

  it("no son movimientos", () => {
    expect(p("NEQUI: No te alcanzo para pagar 275.385,22 en aliexpress")).toBeNull();
    expect(p("Bancolombia: $1.159.970 suman tus gastos en 3 meses,Nombre. Cuidalos por un buen puntaje.")).toBeNull();
    expect(p("Bancolombia: Nombre, $999.100 sumarian tus gastos en 2026. Conocelos en App Mi Bancolombia")).toBeNull();
    expect(parse("[DiDi]Valor pendiente de pago: Un arrendador solicito el pago del arrendamiento que realizaste el 06 de mar..", null, owner, true)).toBeNull();
    expect(parse("¡Aún estás a tiempo, Nombre Usuario!. Quedan pocas misiones y poco tiempo. Acelera tu camino y aprovecha la experiencia completa de Nu.", "NU", owner, true)).toBeNull();
    expect(p("Banco de Bogota 04/04/2026 NOMBRE se ha asignado llave Celular 3000000009 a tu cuenta terminada en 2465,ahora podras recibir transferencias de forma inmediata.", "BOGOTA")).toBeNull();
  });
});
