import { NextResponse, type NextRequest } from "next/server";
import { isAdminRequest } from "@/lib/session";

export async function middleware(req: NextRequest) {
  if (await isAdminRequest(req)) return NextResponse.next();
  if (req.nextUrl.pathname.startsWith("/api/")) {
    return NextResponse.json(
      { error: "UNAUTHORIZED", message: "Sesión de administrador requerida" },
      { status: 401, headers: { "Cache-Control": "no-store" } },
    );
  }
  const url = req.nextUrl.clone();
  url.pathname = "/login";
  url.search = "";
  return NextResponse.redirect(url);
}

// Panel y APIs de administración. /login, /api/auth, /api/v1 y /api/cron quedan fuera.
export const config = { matcher: ["/", "/api/admin/:path*"] };
