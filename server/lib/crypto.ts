import { createHash, randomBytes, timingSafeEqual } from "node:crypto";

export function sha256(data: string | Buffer): Buffer {
  return createHash("sha256").update(data).digest();
}

/** Token de dispositivo: "fin_" + 32 bytes base64url. */
export function newDeviceToken(): string {
  return "fin_" + randomBytes(32).toString("base64url");
}

export function safeEqualStr(a: string, b: string): boolean {
  return timingSafeEqual(sha256(a), sha256(b));
}
