// Compatible con Edge (middleware) y Node: solo usa Web Crypto.
export const SESSION_COOKIE = "fin_session";
export const SESSION_MAX_AGE_S = 7 * 24 * 3600;

const enc = new TextEncoder();

function b64url(buf: ArrayBuffer): string {
  let s = "";
  const bytes = new Uint8Array(buf);
  for (let i = 0; i < bytes.length; i++) s += String.fromCharCode(bytes[i]);
  return btoa(s).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
}

async function hmac(secret: string, data: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, [
    "sign",
  ]);
  return b64url(await crypto.subtle.sign("HMAC", key, enc.encode(data)));
}

function constEq(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

/** SESSION_SECRET o, si falta, sha256("fin-session:" + ADMIN_PASSWORD). */
export async function sessionSecret(): Promise<string | null> {
  const s = process.env.SESSION_SECRET;
  if (s) return s;
  const p = process.env.ADMIN_PASSWORD;
  if (!p) return null;
  return b64url(await crypto.subtle.digest("SHA-256", enc.encode("fin-session:" + p)));
}

export async function createSessionToken(secret: string): Promise<string> {
  const exp = Date.now() + SESSION_MAX_AGE_S * 1000;
  const nonce = b64url(crypto.getRandomValues(new Uint8Array(12)).buffer as ArrayBuffer);
  const payload = `${exp}.${nonce}`;
  return `${payload}.${await hmac(secret, payload)}`;
}

export async function verifySessionToken(token: string | undefined, secret: string | null): Promise<boolean> {
  if (!token || !secret) return false;
  const parts = token.split(".");
  if (parts.length !== 3) return false;
  const [exp, nonce, sig] = parts;
  if (!(Number(exp) > Date.now())) return false;
  return constEq(sig, await hmac(secret, `${exp}.${nonce}`));
}

export async function isAdminRequest(req: { cookies: { get(name: string): { value: string } | undefined } }) {
  return verifySessionToken(req.cookies.get(SESSION_COOKIE)?.value, await sessionSecret());
}
