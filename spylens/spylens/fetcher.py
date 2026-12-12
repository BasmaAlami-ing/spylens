"""Téléchargement poli : robots.txt, limitation de débit, nouvelles tentatives, cache."""

from __future__ import annotations

import json
import time
from typing import Any, Callable, Optional
from urllib.parse import urlparse
from urllib.robotparser import RobotFileParser

import httpx

DEFAULT_USER_AGENT = "SpyLensBot/0.1 (price monitoring)"


class FetchError(Exception):
    """Le téléchargement a échoué."""


class RobotsDisallowed(FetchError):
    """robots.txt interdit l'accès à cette URL."""


class Fetcher:
    def __init__(
        self,
        user_agent: str = DEFAULT_USER_AGENT,
        min_delay: float = 1.0,
        max_retries: int = 3,
        timeout: float = 15.0,
        respect_robots: bool = True,
        cache_ttl: float = 300.0,
        backoff_base: float = 1.0,
        client: Optional[httpx.Client] = None,
        sleep: Callable[[float], None] = time.sleep,
        clock: Callable[[], float] = time.monotonic,
    ) -> None:
        self.user_agent = user_agent
        self.min_delay = min_delay
        self.max_retries = max_retries
        self.respect_robots = respect_robots
        self.cache_ttl = cache_ttl
        self.backoff_base = backoff_base
        self.sleep = sleep
        self.clock = clock
        self.client = client or httpx.Client(timeout=timeout, follow_redirects=True)
        self._last_request: dict[str, float] = {}
        self._robots: dict[str, RobotFileParser] = {}
        self._cache: dict[str, tuple[float, httpx.Response]] = {}

    # -- API publique -------------------------------------------------------
    def get_text(self, url: str) -> str:
        return self._get(url).text

    def get_json(self, url: str) -> Any:
        try:
            return json.loads(self._get(url).text)
        except ValueError as exc:
            raise FetchError(f"Réponse non JSON pour {url}") from exc

    # -- interne ------------------------------------------------------------
    def _headers(self) -> dict[str, str]:
        return {"User-Agent": self.user_agent, "Accept-Language": "en,fr;q=0.8"}

    def _throttle(self, host: str) -> None:
        last = self._last_request.get(host)
        if last is not None:
            wait = self.min_delay - (self.clock() - last)
            if wait > 0:
                self.sleep(wait)
        self._last_request[host] = self.clock()

    def _robots_for(self, origin: str, host: str) -> RobotFileParser:
        if origin in self._robots:
            return self._robots[origin]
        parser = RobotFileParser()
        try:
            self._throttle(host)
            resp = self.client.get(f"{origin}/robots.txt", headers=self._headers())
            if resp.status_code == 200:
                parser.parse(resp.text.splitlines())
            elif resp.status_code in (401, 403):
                parser.disallow_all = True
            else:
                parser.allow_all = True
        except httpx.HTTPError:
            parser.allow_all = True
        self._robots[origin] = parser
        return parser

    @staticmethod
    def _retry_after(resp: httpx.Response) -> Optional[float]:
        value = resp.headers.get("Retry-After")
        try:
            return float(value) if value is not None else None
        except ValueError:
            return None

    def _get(self, url: str) -> httpx.Response:
        cached = self._cache.get(url)
        if cached and self.clock() - cached[0] < self.cache_ttl:
            return cached[1]

        parsed = urlparse(url)
        if parsed.scheme not in ("http", "https") or not parsed.netloc:
            raise FetchError(f"URL invalide : {url}")
        origin = f"{parsed.scheme}://{parsed.netloc}"

        if self.respect_robots and not self._robots_for(origin, parsed.netloc).can_fetch(
            self.user_agent, url
        ):
            raise RobotsDisallowed(f"robots.txt interdit : {url}")

        last_error: object = None
        for attempt in range(self.max_retries + 1):
            delay = min(self.backoff_base * (2**attempt), 30.0)
            self._throttle(parsed.netloc)
            try:
                resp = self.client.get(url, headers=self._headers())
            except httpx.HTTPError as exc:
                last_error = exc
            else:
                if resp.status_code == 429 or resp.status_code >= 500:
                    last_error = f"HTTP {resp.status_code}"
                    retry_after = self._retry_after(resp)
                    if retry_after is not None:
                        delay = min(retry_after, 30.0)
                elif resp.status_code >= 400:
                    raise FetchError(f"HTTP {resp.status_code} pour {url}")
                else:
                    self._cache[url] = (self.clock(), resp)
                    return resp
            if attempt < self.max_retries:
                self.sleep(delay)
        raise FetchError(f"Échec après {self.max_retries + 1} tentatives : {last_error}")
