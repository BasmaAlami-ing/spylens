"""Ligne de commande : python -m spylens.cli product <url> | store <url>"""

from __future__ import annotations

import argparse
import json
import sys

from .fetcher import Fetcher
from .parsers.generic import load_site_configs
from .pipeline import Extractor


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(prog="spylens", description="Extraction de données produit")
    parser.add_argument("--sites", help="fichier sites.yaml avec des sélecteurs par site")
    parser.add_argument("--delay", type=float, default=1.0, help="délai minimum entre requêtes (s)")
    sub = parser.add_subparsers(dest="command", required=True)

    p_product = sub.add_parser("product", help="extraire un produit depuis l'URL de sa page")
    p_product.add_argument("url")

    p_store = sub.add_parser("store", help="extraire le catalogue d'une boutique Shopify")
    p_store.add_argument("url")
    p_store.add_argument("--limit", type=int, help="nombre maximum de produits")

    args = parser.parse_args(argv)
    configs = load_site_configs(args.sites) if args.sites else {}
    extractor = Extractor(Fetcher(min_delay=args.delay), site_configs=configs)

    if args.command == "product":
        result = extractor.extract_product(args.url)
    else:
        result = extractor.extract_store(args.url, limit=args.limit)

    print(json.dumps(result.to_dict(), ensure_ascii=False, indent=2))
    for error in result.errors:
        print(f"[avertissement] {error}", file=sys.stderr)
    return 0 if result.ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
