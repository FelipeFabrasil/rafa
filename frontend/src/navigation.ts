const STORAGE_KEY = "movimente.appHistory";

export function isLoginPath(path: string) {
  return path === "/login" || path.startsWith("/login?");
}

export function locationPath(pathname: string, search: string) {
  return `${pathname}${search}`;
}

export function historyIndex() {
  const idx = window.history.state?.idx;
  return typeof idx === "number" ? idx : 0;
}

function readAppHistory(): string[] {
  try {
    const raw = sessionStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as unknown;
    return Array.isArray(parsed) ? parsed.map((item) => (typeof item === "string" ? item : "")) : [];
  } catch {
    return [];
  }
}

function writeAppHistory(entries: string[]) {
  sessionStorage.setItem(STORAGE_KEY, JSON.stringify(entries));
}

export function recordAppHistory(path: string, idx: number) {
  const entries = readAppHistory();
  entries[idx] = path;
  writeAppHistory(entries.slice(0, idx + 1));
}

export function previousAppPath(currentPath: string, idx: number) {
  const entries = readAppHistory();
  for (let cursor = Math.min(idx, entries.length) - 1; cursor >= 0; cursor -= 1) {
    const candidate = entries[cursor];
    if (!candidate || isLoginPath(candidate) || candidate === currentPath) continue;
    return { path: candidate, steps: idx - cursor };
  }
  return null;
}
