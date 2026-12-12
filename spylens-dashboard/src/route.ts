// Navigation par l'adresse : #page?param=valeur (garde le bouton « précédent » du navigateur)

export interface Route {
  page: string;
  params: URLSearchParams;
}

export function readRoute(): Route {
  const raw = window.location.hash.replace(/^#/, "");
  const [page, query = ""] = raw.split("?");
  return { page: page || "overview", params: new URLSearchParams(query) };
}

export function routeHref(page: string, params: Record<string, string | number | undefined> = {}): string {
  const q = new URLSearchParams();
  for (const [k, v] of Object.entries(params)) if (v !== undefined && v !== "") q.set(k, String(v));
  const s = q.toString();
  return `#${page}${s ? `?${s}` : ""}`;
}

export function navigate(page: string, params: Record<string, string | number | undefined> = {}): void {
  window.location.hash = routeHref(page, params);
}
