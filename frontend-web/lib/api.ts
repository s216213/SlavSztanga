import {
  cacheOfflineGet,
  readOfflineGet,
} from "./offline";
import type { Session } from "./types";

const ACCESS_KEY = "slavsztanga.access";

export class ApiError extends Error {
  status: number;
  code?: string;

  constructor(message: string, status: number, code?: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export function apiOrigin() {
  const raw = process.env.NEXT_PUBLIC_API_URL;
  if (!raw) return "";
  return raw.replace(/\/$/, "");
}

let memoryToken: string | null = null;

export function readAccess() {
  if (memoryToken) return memoryToken;
  if (typeof window === "undefined") return null;
  memoryToken = sessionStorage.getItem(ACCESS_KEY);
  return memoryToken;
}

export function writeAccess(token: string | null) {
  memoryToken = token;
  if (typeof window === "undefined") return;
  if (token) sessionStorage.setItem(ACCESS_KEY, token);
  else sessionStorage.removeItem(ACCESS_KEY);
  window.dispatchEvent(new Event("slavsztanga-auth"));
}

export async function tryRefresh() {
  let response: Response;
  try {
    response = await fetch(`${apiOrigin()}/api/v1/auth/refresh`, {
      method: "POST",
      credentials: "include",
      headers: { "Content-Type": "application/json" },
      body: "{}",
    });
  } catch {
    // Brak sieci to nie wylogowanie: sesja i cache offline zostają.
    return false;
  }
  if (!response.ok) {
    writeAccess(null);
    return false;
  }
  const data = (await response.json()) as Session;
  writeAccess(data.access_token);
  return true;
}

const VIEW_KEY = "slavsztanga.view";

export function readView() {
  if (typeof window === "undefined") return null;
  return sessionStorage.getItem(VIEW_KEY);
}

export function writeView(athleteId: string | null) {
  if (typeof window === "undefined") return;
  if (athleteId) sessionStorage.setItem(VIEW_KEY, athleteId);
  else sessionStorage.removeItem(VIEW_KEY);
  window.dispatchEvent(new Event("slavsztanga-view"));
}

export async function api<T>(path: string, init: RequestInit = {}, retry = true): Promise<T> {
  const method = (init.method ?? "GET").toUpperCase();
  if (readView() && method !== "GET" && method !== "HEAD") {
    throw new ApiError("Podgląd jako zawodnik jest tylko do odczytu", 403);
  }
  const headers = new Headers(init.headers);
  const view = readView();
  if (view) headers.set("x-view-as", view);
  const token = readAccess();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  let response: Response;
  try {
    response = await fetch(`${apiOrigin()}/api/v1${path}`, {
      ...init,
      headers,
      credentials: "include",
    });
  } catch {
    // Offline: odczyt z ostatniego pobrania (per konto), zapis z błędem.
    if (method === "GET") {
      const cached = readOfflineGet(path, view);
      if (cached) {
        window.dispatchEvent(
          new CustomEvent("slavsztanga-offline-data", { detail: cached.at }),
        );
        return cached.data as T;
      }
    }
    throw new ApiError(
      method === "GET"
        ? "Brak połączenia i brak zapisanych danych offline."
        : "Brak połączenia — zapis nie został wysłany. Spróbuj ponownie, gdy wróci internet.",
      0,
      "offline",
    );
  }
  if (response.status === 401 && retry && path !== "/auth/login") {
    const refreshed = await tryRefresh();
    if (refreshed) return api<T>(path, init, false);
  }
  if (!response.ok) {
    const body = (await response.json().catch(() => null)) as {
      error?: string;
      code?: string;
    } | null;
    throw new ApiError(body?.error ?? "Błąd serwera", response.status, body?.code);
  }
  const text = await response.text();
  if (!text) return undefined as T;
  const data = JSON.parse(text) as T;
  if (method === "GET") cacheOfflineGet(path, view, data);
  return data;
}

export function wsUrl(ticket: string) {
  const origin = apiOrigin() || window.location.origin;
  const url = new URL(origin);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  url.pathname = "/api/v1/ws";
  // Jednorazowy ticket (30 s) zamiast access tokenu w URL — token nie
  // trafia do logów proxy ani historii przeglądarki.
  url.search = `ticket=${encodeURIComponent(ticket)}`;
  return url.toString();
}

/** Pobiera plik binarny z API (np. raport PDF) z autoryzacją i odświeżeniem sesji. */
export async function apiDownload(path: string, retry = true): Promise<{ blob: Blob; filename: string }> {
  const headers = new Headers();
  const view = readView();
  if (view) headers.set("x-view-as", view);
  const token = readAccess();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  const response = await fetch(`${apiOrigin()}/api/v1${path}`, {
    headers,
    credentials: "include",
  });
  if (response.status === 401 && retry) {
    const refreshed = await tryRefresh();
    if (refreshed) return apiDownload(path, false);
  }
  if (!response.ok) {
    const body = (await response.json().catch(() => null)) as { error?: string } | null;
    throw new ApiError(body?.error ?? "Nie udało się pobrać pliku", response.status);
  }
  const disposition = response.headers.get("content-disposition") ?? "";
  const match = disposition.match(/filename="([^"]+)"/);
  return { blob: await response.blob(), filename: match?.[1] ?? "raport.pdf" };
}

export function saveBlob(filename: string, blob: Blob) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}
