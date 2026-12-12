import pytest

from spylens.utils import domain_of, parse_price


@pytest.mark.parametrize(
    "text, expected",
    [
        ("80 €", (80.0, "EUR")),
        ("$1,299.99", (1299.99, "USD")),
        ("1 299,99 €", (1299.99, "EUR")),
        ("1.299,99 EUR", (1299.99, "EUR")),
        ("£12.50", (12.5, "GBP")),
        ("499 DH", (499.0, "MAD")),
        ("1,299", (1299.0, None)),
        ("80.00", (80.0, None)),
        ("12,5", (12.5, None)),
        ("Prix : 45 MAD", (45.0, "MAD")),
    ],
)
def test_parse_price(text, expected):
    assert parse_price(text) == expected


def test_parse_price_numbers_and_empty():
    assert parse_price(19.999) == (20.0, None)
    assert parse_price(None) == (None, None)
    assert parse_price("gratuit") == (None, None)
    assert parse_price(True) == (None, None)


def test_domain_of():
    assert domain_of("https://www.Exemple.com/a/b") == "exemple.com"
    assert domain_of("http://shop.exemple.com") == "shop.exemple.com"
