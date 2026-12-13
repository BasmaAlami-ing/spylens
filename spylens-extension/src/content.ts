/**
 * Content script : injecté dans chaque page.
 * Extrait les données produit directement depuis le DOM.
 */

interface ExtractedProduct {
  url: string;
  title: string | null;
  price: number | null;
  currency: string | null;
  in_stock: boolean | null;
  image: string | null;
  vendor: string | null;
  source: string;
  variants: { title: string; price: number | null }[];
}

// ── Helpers ────────────────────────────────────────────────────────────────

/**
 * Lien de l'image d'un produit JSON-LD. Selon les sites, « image » est un lien,
 * une liste de liens ou d'objets, ou un objet ImageObject {"url": …} : on renvoie toujours un lien.
 */
function imageUrl(value: unknown): string | null {
  if (typeof value === "string") return value.trim() || null;
  if (Array.isArray(value)) {
    for (const item of value) {
      const url = imageUrl(item);
      if (url) return url;
    }
    return null;
  }
  if (value && typeof value === "object") {
    const obj = value as { url?: unknown; contentUrl?: unknown };
    return imageUrl(obj.url) ?? imageUrl(obj.contentUrl);
  }
  return null;
}

function getMeta(property: string): string | null {
  const el =
    document.querySelector(`meta[property="${property}"]`) ||
    document.querySelector(`meta[name="${property}"]`);
  return el?.getAttribute("content")?.trim() || null;
}

function parsePrice(text: string | null): { price: number | null; currency: string | null } {
  if (!text) return { price: null, currency: null };
  const SYMBOLS: Record<string, string> = { "€": "EUR", "$": "USD", "£": "GBP", "د.م": "MAD" };
  let currency: string | null = null;
  for (const [sym, code] of Object.entries(SYMBOLS)) {
    if (text.includes(sym)) { currency = code; break; }
  }
  if (!currency) {
    const m = text.match(/\b(EUR|USD|GBP|MAD|CAD|AUD|CHF|DH)\b/i);
    if (m) currency = m[1].toUpperCase() === "DH" ? "MAD" : m[1].toUpperCase();
  }
  const clean = text.replace(/[^\d.,]/g, "");
  if (!clean) return { price: null, currency };
  let num = clean;
  if (clean.includes(".") && clean.includes(",")) {
    const dotIdx = clean.lastIndexOf(".");
    const comIdx = clean.lastIndexOf(",");
    if (dotIdx > comIdx) num = clean.replace(/,/g, "");
    else num = clean.replace(/\./g, "").replace(",", ".");
  } else if (clean.includes(",")) {
    const parts = clean.split(",");
    if (parts[parts.length - 1].length === 3 && parts.length > 1) num = clean.replace(/,/g, "");
    else num = clean.replace(",", ".");
  }
  const price = parseFloat(num);
  return { price: isNaN(price) ? null : Math.round(price * 100) / 100, currency };
}

// ── Extracteur JSON-LD ─────────────────────────────────────────────────────

// eslint-disable-next-line @typescript-eslint/no-explicit-any
type Json = Record<string, any>;

/** Tous les objets JSON-LD de la page, y compris ceux des « @graph ». */
function jsonLdNodes(): Json[] {
  const nodes: Json[] = [];
  const visit = (value: unknown) => {
    if (Array.isArray(value)) { value.forEach(visit); return; }
    if (value && typeof value === "object") {
      const node = value as Json;
      nodes.push(node);
      if (node["@graph"]) visit(node["@graph"]);
    }
  };
  for (const script of document.querySelectorAll('script[type="application/ld+json"]')) {
    try { visit(JSON.parse(script.textContent || "")); } catch { /* JSON invalide */ }
  }
  return nodes;
}

function hasType(node: Json, type: string): boolean {
  const t = node["@type"];
  return Array.isArray(t) ? t.includes(type) : t === type;
}

function availability(value: unknown): boolean | null {
  const a = String(value ?? "");
  if (/InStock|LimitedAvailability|OnlineOnly|InStoreOnly/.test(a)) return true;
  if (/OutOfStock|SoldOut|Discontinued/.test(a)) return false;
  return null;
}

/**
 * Prix, devise et stock d'une ou plusieurs offres. Le prix peut être dans « price », « lowPrice »
 * (AggregateOffer) ou « priceSpecification.price » (boutiques Shopify récentes, ex. The Barn).
 */
function offerInfo(offers: unknown): { price: number | null; currency: string | null; in_stock: boolean | null } {
  const list = (Array.isArray(offers) ? offers : offers ? [offers] : []) as Json[];
  for (const offer of list) {
    const specs = (Array.isArray(offer.priceSpecification) ? offer.priceSpecification : [offer.priceSpecification]) as (Json | undefined)[];
    const spec = specs.find((s) => s?.price != null);
    const raw = offer.price ?? offer.lowPrice ?? spec?.price;
    if (raw == null) continue;
    const parsed = parsePrice(String(raw));
    if (parsed.price === null) continue;
    const code = offer.priceCurrency ?? spec?.priceCurrency;
    return {
      price: parsed.price,
      currency: parsed.currency ?? (typeof code === "string" ? code.toUpperCase() : null),
      in_stock: availability(offer.availability),
    };
  }
  return { price: null, currency: null, in_stock: availability(list[0]?.availability) };
}

function extractFromJsonLd(): ExtractedProduct | null {
  const nodes = jsonLdNodes();
  const byId = new Map<string, Json>();
  for (const n of nodes) if (typeof n["@id"] === "string") byId.set(n["@id"], n);
  // Une variante peut n'être qu'un renvoi {"@id": …} vers un objet décrit ailleurs dans la page
  const resolve = (n: Json): Json =>
    typeof n?.["@id"] === "string" && Object.keys(n).length === 1 ? byId.get(n["@id"]) ?? n : n;
  const named = (n: Json) => typeof n.name === "string" && n.name.trim() !== "";

  // Le groupe (produit à variantes) est prioritaire sur ses variantes, décrites comme des Product
  const main = nodes.find((n) => hasType(n, "ProductGroup") && named(n))
    ?? nodes.find((n) => hasType(n, "Product") && named(n));
  if (!main) return null;

  const variantNodes = (Array.isArray(main.hasVariant) ? main.hasVariant : []).map(resolve).filter(Boolean) as Json[];
  const variants = variantNodes.map((v) => ({ title: typeof v.name === "string" ? v.name : "", ...offerInfo(v.offers) }));

  let { price, currency, in_stock } = offerInfo(main.offers);
  if (price === null) {
    // Groupe sans offre : prix de la première variante disponible (sinon de la première avec un prix)
    const chosen = variants.find((v) => v.price !== null && v.in_stock !== false) ?? variants.find((v) => v.price !== null);
    if (chosen) { price = chosen.price; currency = chosen.currency; }
  }
  if (in_stock === null && variants.some((v) => v.in_stock !== null)) {
    in_stock = variants.some((v) => v.in_stock === true) ? true
      : variants.every((v) => v.in_stock === false) ? false : null;
  }

  return {
    url: window.location.href,
    title: main.name.trim(),
    price,
    currency,
    in_stock,
    image: imageUrl(main.image) ?? imageUrl(variantNodes[0]?.image) ?? getMeta("og:image"),
    vendor: typeof main.brand === "string" ? main.brand : main.brand?.name ?? null,
    source: "jsonld",
    variants: variants.map((v) => ({ title: v.title, price: v.price })),
  };
}

// ── Extracteur Shopify window.ShopifyAnalytics ─────────────────────────────

function extractFromShopify(): ExtractedProduct | null {
  try {
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const w = window as any;
    const meta = w.ShopifyAnalytics?.meta?.product || w.meta?.product;

    // Fallback : lire le JSON produit dans les balises script Shopify
    if (!meta) {
      const scripts = document.querySelectorAll('script[type="application/json"]');
      for (const script of scripts) {
        try {
          const data = JSON.parse(script.textContent || "");
          if (data.price || data.variants) {
            const price = data.price ? data.price / 100 : (data.variants?.[0]?.price / 100);
            const title = data.title || document.querySelector("h1")?.textContent?.trim() || null;
            if (price && title) {
              return {
                url: window.location.href,
                title,
                price,
                currency: getMeta("og:price:currency") || null,
                in_stock: data.available ?? null,
                image: getMeta("og:image"),
                vendor: data.vendor || null,
                source: "shopify-json",
                variants: (data.variants || []).map((v: { title?: string; price?: number }) => ({
                  title: v.title || "",
                  price: v.price ? v.price / 100 : null,
                })),
              };
            }
          }
        } catch { /* ignore */ }
      }
      return null;
    }

    const variant = meta.variants?.[0];
    const price = variant?.price ? variant.price / 100 : null;
    const currency = w.Shopify?.currency?.active || getMeta("og:price:currency") || null;
    return {
      url: window.location.href,
      title: meta.title || null,
      price,
      currency,
      in_stock: variant?.available ?? null,
      image: getMeta("og:image"),
      vendor: meta.vendor || null,
      source: "shopify-js",
      variants: (meta.variants || []).map((v: { title?: string; price?: number; available?: boolean }) => ({
        title: v.title || "",
        price: v.price ? v.price / 100 : null,
      })),
    };
  } catch { return null; }
}

// ── Extracteur Open Graph / heuristiques ───────────────────────────────────

function extractFromMeta(): ExtractedProduct | null {
  const title = getMeta("og:title") || document.querySelector("h1")?.textContent?.trim() || null;

  // Essayer plusieurs sources de prix
  const rawPrice =
    getMeta("product:price:amount") ||
    getMeta("og:price:amount") ||
    document.querySelector('[class*="price"]:not([class*="old"]):not([class*="compare"]):not([class*="was"])')?.textContent ||
    null;

  const { price, currency } = parsePrice(rawPrice);
  if (!title || price === null) return null;

  const avail = getMeta("product:availability") || getMeta("og:availability") || "";
  const in_stock = avail.toLowerCase().includes("in stock") ? true
    : avail.toLowerCase().includes("out") ? false
    : null;

  return {
    url: window.location.href,
    title,
    price,
    currency: getMeta("product:price:currency") || getMeta("og:price:currency") || currency,
    in_stock,
    image: getMeta("og:image"),
    vendor: getMeta("og:site_name"),
    source: "meta",
    variants: [],
  };
}

// ── Combinaison des extracteurs ───────────────────────────────────────────

function firstValue<T>(values: (T | null | undefined)[]): T | null {
  for (const v of values) if (v !== null && v !== undefined && (v as unknown) !== "") return v;
  return null;
}

/**
 * Chaque extracteur peut ne trouver qu'une partie des informations (ex. JSON-LD sans prix,
 * mais prix dans og:price:amount) : on complète avec les suivants au lieu de s'arrêter au premier.
 * Ordre de confiance : JSON-LD, puis données Shopify, puis balises meta et heuristiques.
 */
function extractProduct(): ExtractedProduct | null {
  const found = [extractFromJsonLd(), extractFromShopify(), extractFromMeta()]
    .filter((p): p is ExtractedProduct => p !== null);
  if (found.length === 0) return null;
  const main = found[0];
  const priced = found.find((p) => p.price !== null);   // prix et devise viennent de la même source
  return {
    url: window.location.href,
    title: firstValue(found.map((p) => p.title)),
    price: priced?.price ?? null,
    currency: priced?.currency ?? firstValue(found.map((p) => p.currency)),
    in_stock: firstValue(found.map((p) => p.in_stock)),
    image: firstValue(found.map((p) => p.image)),
    vendor: firstValue(found.map((p) => p.vendor)),
    source: priced && priced !== main ? `${main.source}+${priced.source}` : main.source,
    variants: found.find((p) => p.variants.length > 0)?.variants ?? [],
  };
}

// ── Écoute les messages du panneau ────────────────────────────────────────

chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  if (message.type === "GET_CURRENT_URL") {
    sendResponse({ url: window.location.href });
  }

  if (message.type === "EXTRACT_PRODUCT") {
    sendResponse({ product: extractProduct() });
  }

  return true;
});
