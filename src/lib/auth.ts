import { createHmac, timingSafeEqual } from "node:crypto";
import { cookies } from "next/headers";

const COOKIE = "rafa_session";

function secret(): string {
  return process.env.SESSION_SECRET?.trim() || "rafa-dev-session";
}

function staffUser(): string {
  return process.env.STAFF_USER?.trim() || "equipe";
}

function staffPassword(): string {
  return process.env.STAFF_PASSWORD?.trim() || "rafa123";
}

function sign(value: string): string {
  return createHmac("sha256", secret()).update(value).digest("hex");
}

function safeEqual(a: string, b: string): boolean {
  const left = Buffer.from(a);
  const right = Buffer.from(b);
  if (left.length !== right.length) return false;
  return timingSafeEqual(left, right);
}

export function checkCredentials(user: string, password: string): boolean {
  return safeEqual(user, staffUser()) && safeEqual(password, staffPassword());
}

export function createSessionValue(user: string): string {
  const payload = `${user}.${Date.now()}`;
  return `${payload}.${sign(payload)}`;
}

export function sessionUser(value: string | undefined): string | null {
  if (!value) return null;
  const parts = value.split(".");
  if (parts.length !== 3) return null;
  const [user, issued, signature] = parts;
  const payload = `${user}.${issued}`;
  if (!safeEqual(signature, sign(payload))) return null;
  if (user !== staffUser()) return null;
  return user;
}

export async function getSessionUser(): Promise<string | null> {
  const jar = await cookies();
  return sessionUser(jar.get(COOKIE)?.value);
}

export async function setSessionCookie(user: string) {
  const jar = await cookies();
  jar.set(COOKIE, createSessionValue(user), {
    httpOnly: true,
    sameSite: "lax",
    path: "/",
    maxAge: 60 * 60 * 12,
  });
}

export async function clearSessionCookie() {
  const jar = await cookies();
  jar.delete(COOKIE);
}

export const SESSION_COOKIE = COOKIE;
