"""Draws the sponsors of the README as sponsors.svg.

Usage: python3 sponsors.py OUTPUT, with a token of the maintainer in SPONSORS_TOKEN.
Only public, active, monthly sponsorships of at least MINIMUM dollars are shown.
"""
import base64
import json
import os
import sys
import urllib.request
from html import escape

MINIMUM = 25
WIDTH = 830
CELL = 138
AVATAR = 72
PER_ROW = WIDTH // CELL

QUERY = """query($after: String) { viewer { sponsorshipsAsMaintainer(first: 100, after: $after, activeOnly: true, includePrivate: false) {
  pageInfo { hasNextPage endCursor }
  nodes {
    isOneTimePayment privacyLevel tierSelectedAt
    tier { monthlyPriceInDollars }
    sponsorEntity { ... on User { login name avatarUrl(size: 144) } ... on Organization { login name avatarUrl(size: 144) } }
  }
} } }"""


def ask(token, after=None):
    body = json.dumps({"query": QUERY, "variables": {"after": after}}).encode()
    headers = {"Authorization": f"Bearer {token}", "Content-Type": "application/json", "User-Agent": "sponsors-image"}
    with urllib.request.urlopen(urllib.request.Request("https://api.github.com/graphql", body, headers), timeout=30) as answer:
        result = json.load(answer)
    # GitHub reports missing permissions here and not with the status. Stopping keeps the old picture
    if result.get("errors"):
        sys.exit("GitHub answered: " + "; ".join(error["message"] for error in result["errors"]))
    return result["data"]["viewer"]["sponsorshipsAsMaintainer"]


def load_all(token):
    nodes, after = [], None
    while True:
        page = ask(token, after)
        nodes += page["nodes"]
        if not page["pageInfo"]["hasNextPage"]:
            return nodes
        after = page["pageInfo"]["endCursor"]


def choose(nodes):
    """The sponsors to show, the longest supporters first."""
    if any(node["tier"] is None for node in nodes if node["privacyLevel"] == "PUBLIC"):
        sys.exit("The token cannot see the tiers. It has to belong to the maintainer and needs the scope read:user.")
    chosen = [
        node for node in nodes
        if node["privacyLevel"] == "PUBLIC" and not node["isOneTimePayment"] and node["sponsorEntity"]
        and node["tier"]["monthlyPriceInDollars"] >= MINIMUM
    ]
    return [node["sponsorEntity"] for node in sorted(chosen, key=lambda node: node["tierSelectedAt"] or "")]


def picture(url):
    """The picture as part of the file, because an SVG in a README cannot load anything."""
    with urllib.request.urlopen(url, timeout=30) as answer:
        return f"data:{answer.headers.get_content_type()};base64,{base64.b64encode(answer.read()).decode()}"


def draw(sponsors, load=picture):
    rows = [sponsors[i:i + PER_ROW] for i in range(0, len(sponsors), PER_ROW)]
    height = len(rows) * 124 + 8 if rows else 64
    label = "Sponsors: " + ", ".join(s["name"] or s["login"] for s in sponsors) if sponsors else "No sponsors yet"
    parts = [
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{WIDTH}" height="{height}" viewBox="0 0 {WIDTH} {height}" role="img" aria-label="{escape(label)}">',
        # One gray for light and dark pages: the theme of GitHub can differ from the one of the system
        "<style>text{font:600 14px -apple-system,'Segoe UI',Helvetica,Arial,sans-serif;fill:#7d8590;text-anchor:middle}</style>",
    ]
    if not sponsors:
        parts.append(f'<text x="{WIDTH // 2}" y="38">Your name or logo could be the first one here 💚</text>')
    for y, row in enumerate(rows):
        start = (WIDTH - len(row) * CELL) / 2
        for x, sponsor in enumerate(row):
            middle, top, key = start + x * CELL + CELL / 2, y * 124 + 8, f"c{y}-{x}"
            name = sponsor["name"] or sponsor["login"]
            name = name if len(name) <= 16 else name[:15].rstrip() + "…"
            parts += [
                f'<clipPath id="{key}"><circle cx="{middle}" cy="{top + AVATAR / 2}" r="{AVATAR / 2}"/></clipPath>',
                f'<image x="{middle - AVATAR / 2}" y="{top}" width="{AVATAR}" height="{AVATAR}" clip-path="url(#{key})" href="{load(sponsor["avatarUrl"])}"/>',
                f'<text x="{middle}" y="{top + AVATAR + 24}">{escape(name)}</text>',
            ]
    return "\n".join(parts + ["</svg>", ""])


if __name__ == "__main__":
    secret = os.environ.get("SPONSORS_TOKEN")
    if not secret:
        sys.exit("The secret SPONSORS_TOKEN is missing.")
    people = choose(load_all(secret))
    with open(sys.argv[1], "w", encoding="utf-8", newline="\n") as file:
        file.write(draw(people))
    print(f"{len(people)} sponsors")
