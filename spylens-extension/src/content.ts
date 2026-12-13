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

function extractFromJsonLd(): ExtractedProduct | null {
  const scripts = document.querySelectorAll('script[type="application/ld+json"]');
  for (const script of scripts) {
    try {
      const data = JSON.parse(script.textContent || "");
      const nodes = Array.isArray(data) ? data : [data, ...(data["@graph"] || [])];
      for (const node of nodes) {
        if (!["Product", "ProductGroup"].includes(node["@type"])) continue;
        const title = node.name?.trim();
        if (!title) continue;
        const offer = Array.isArray(node.offers) ? node.offers[0] : node.offers;
        const { price, currency } = parsePrice(String(offer?.price ?? offer?.lowPrice ?? ""));
        const avail = offer?.availability || "";
        const in_stock = avail.includes("InStock") ? true : avail.includes("OutOfStock") ? false : null;
        const image = imageUrl(node.image) ?? getMeta("og:image");
        const variants = (node.hasVariant || []).map((v: { name?: string; offers?: { price?: string | number } }) => ({
          title: v.name || "",
          price: parsePrice(String(v.offers?.price ?? "")).price,
        }));
        // Devise : celle du texte du prix, sinon le champ standard priceCurrency (« EUR »)
        const code = currency ?? (typeof offer?.priceCurrency === "string" ? offer.priceCurrency.toUpperCase() : null);
        return { url: window.location.href, title, price, currency: code, in_stock, image, vendor: node.brand?.name || null, source: "jsonld", variants };
      }
    } catch { /* JSON invalide */ }
  }
  return null;
}

// ── Extracteur Shopify window.ShopifyAnalytics ─────────────────────────────

function extractFromShopify(): ExtractedProduct | null {
  try {
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    const w = window as any;
    const meta = w.ShopifyAnalytics?.meta?.product || w.meta?.product;
    if (!meta) return null;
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
  const rawPrice = getMeta("product:price:amount") || getMeta("og:price:amount");
  const { price, currency } = parsePrice(rawPrice || (() => {
    const el = document.querySelector('[class*="price"]:not([class*="old"]):not([class*="was"])');
    return el?.textContent || null;
  })());
  if (!title || price === null) return null;
  const avail = getMeta("product:availability") || getMeta("og:availability") || "";
  const in_stock = avail.toLowerCase().includes("in stock") ? true : avail.toLowerCase().includes("out") ? false : null;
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

// ── Écoute les messages du panneau ────────────────────────────────────────

chrome.runtime.onMessage.addListener((message, _sender, sendResponse) => {
  if (message.type === "GET_CURRENT_URL") {
    sendResponse({ url: window.location.href });
  }

  if (message.type === "EXTRACT_PRODUCT") {
    const product =
      extractFromShopify() ||
      extractFromJsonLd() ||
      extractFromMeta();
    sendResponse({ product });
  }

  return true;
});
