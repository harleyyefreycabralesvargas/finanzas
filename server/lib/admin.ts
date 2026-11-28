import type { NextRequest } from "next/server";
import { ApiError } from "./http";
import { isAdminRequest } from "./session";

/** Defensa en profundidad: el middleware ya protege /api/admin, pero cada handler lo verifica también. */
export async function requireAdmin(req: NextRequest): Promise<void> {
  if (!(await isAdminRequest(req))) throw new ApiError(401, "UNAUTHORIZED", "Sesión de administrador requerida");
}
