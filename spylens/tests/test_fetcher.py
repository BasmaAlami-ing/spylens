import httpx
import pytest

from spylens.fetcher import FetchError, Fetcher, RobotsDisallowed


class Clock:
    def __init__(self):
        self.now = 0.0
        self.sleeps = []

    def time(self):
        return self.now

    def sleep(self, seconds):
        self.sleeps.append(seconds)
        self.now += seconds


def make_fetcher(handler, **kwargs):
    clock = Clock()
    client = httpx.Client(transport=httpx.MockTransport(handler))
    fetcher = Fetcher(client=client, sleep=clock.sleep, clock=clock.time, **kwargs)
    return fetcher, clock


def test_basic_get_and_cache():
    calls = []

    def handler(request):
        calls.append(request.url.path)
        if request.url.path == "/robots.txt":
            return httpx.Response(404)
        return httpx.Response(200, text="bonjour")

    fetcher, _ = make_fetcher(handler)
    assert fetcher.get_text("https://a.com/x") == "bonjour"
    assert fetcher.get_text("https://a.com/x") == "bonjour"
    assert calls.count("/x") == 1  # deuxième appel servi par le cache


def test_robots_disallow():
    def handler(request):
        if request.url.path == "/robots.txt":
            return httpx.Response(200, text="User-agent: *\nDisallow: /prive/")
        return httpx.Response(200, text="ok")

    fetcher, _ = make_fetcher(handler)
    assert fetcher.get_text("https://a.com/public") == "ok"
    with pytest.raises(RobotsDisallowed):
        fetcher.get_text("https://a.com/prive/page")


def test_robots_403_blocks_everything():
    fetcher, _ = make_fetcher(lambda r: httpx.Response(403))
    with pytest.raises(RobotsDisallowed):
        fetcher.get_text("https://a.com/x")


def test_rate_limit_between_requests():
    def handler(request):
        return httpx.Response(404 if request.url.path == "/robots.txt" else 200, text="ok")

    fetcher, clock = make_fetcher(handler, min_delay=2.0, cache_ttl=0)
    fetcher.get_text("https://a.com/1")
    fetcher.get_text("https://a.com/2")
    assert any(s == pytest.approx(2.0) for s in clock.sleeps)


def test_retries_then_success_with_retry_after():
    state = {"n": 0}

    def handler(request):
        if request.url.path == "/robots.txt":
            return httpx.Response(404)
        state["n"] += 1
        if state["n"] == 1:
            return httpx.Response(429, headers={"Retry-After": "7"})
        if state["n"] == 2:
            return httpx.Response(503)
        return httpx.Response(200, text="enfin")

    fetcher, clock = make_fetcher(handler, min_delay=0)
    assert fetcher.get_text("https://a.com/x") == "enfin"
    assert state["n"] == 3
    assert 7.0 in clock.sleeps


def test_gives_up_after_max_retries():
    def handler(request):
        return httpx.Response(404 if request.url.path == "/robots.txt" else 500)

    fetcher, _ = make_fetcher(handler, max_retries=2, min_delay=0)
    with pytest.raises(FetchError):
        fetcher.get_text("https://a.com/x")


def test_client_error_is_not_retried():
    seen = []

    def handler(request):
        seen.append(request.url.path)
        return httpx.Response(404)

    fetcher, _ = make_fetcher(handler, min_delay=0)
    with pytest.raises(FetchError):
        fetcher.get_text("https://a.com/missing")
    assert seen.count("/missing") == 1


def test_get_json_and_invalid_json():
    def handler(request):
        if request.url.path == "/robots.txt":
            return httpx.Response(404)
        if request.url.path == "/ok":
            return httpx.Response(200, json={"a": 1})
        return httpx.Response(200, text="pas du json")

    fetcher, _ = make_fetcher(handler, min_delay=0)
    assert fetcher.get_json("https://a.com/ok") == {"a": 1}
    with pytest.raises(FetchError):
        fetcher.get_json("https://a.com/bad")


def test_rejects_invalid_urls():
    fetcher, _ = make_fetcher(lambda r: httpx.Response(200))
    with pytest.raises(FetchError):
        fetcher.get_text("ftp://a.com/x")
    with pytest.raises(FetchError):
        fetcher.get_text("pas une url")
