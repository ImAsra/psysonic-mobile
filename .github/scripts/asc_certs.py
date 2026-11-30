"""Development certificates on the Apple account, through the App Store Connect API.

Xcode's automatic signing makes a new development certificate on every fresh CI runner, and the
account allows only a few. The TestFlight job notes the ones there before it builds and revokes
afterwards only those that appeared since; certificates made elsewhere are never touched.

    asc_certs.py list > before.txt     # ids of the development certificates, one per line
    asc_certs.py revoke-new before.txt # revoke those not in before.txt

Needs API_KEY_ID, API_ISSUER and the key file at API_KEY_PATH; PyJWT with cryptography.
"""
import json
import os
import sys
import time
import urllib.request

API = "https://api.appstoreconnect.apple.com/v1/certificates"
DEVELOPMENT = {"DEVELOPMENT", "IOS_DEVELOPMENT"}


def development_ids(certs: list[dict]) -> list[str]:
    """The ids of the development certificates in an API answer's data."""
    return [c["id"] for c in certs if c.get("attributes", {}).get("certificateType") in DEVELOPMENT]


def new_ones(before: set[str], now: list[str]) -> list[str]:
    """Development certificates that were not there before, in the order the API gave them."""
    return [i for i in now if i not in before]


def _token() -> str:
    import jwt  # PyJWT, installed by the job

    with open(os.environ["API_KEY_PATH"], encoding="utf-8") as f:
        key = f.read()
    now = int(time.time())
    claims = {"iss": os.environ["API_ISSUER"], "iat": now, "exp": now + 600, "aud": "appstoreconnect-v1"}
    return jwt.encode(claims, key, algorithm="ES256", headers={"kid": os.environ["API_KEY_ID"], "typ": "JWT"})


def _call(method: str, url: str) -> dict:
    req = urllib.request.Request(url, method=method, headers={"Authorization": f"Bearer {_token()}"})
    with urllib.request.urlopen(req, timeout=30) as res:
        body = res.read()
    return json.loads(body) if body else {}


def _development_now() -> list[str]:
    ids: list[str] = []
    url = f"{API}?limit=200"
    while url:
        page = _call("GET", url)
        ids += development_ids(page.get("data", []))
        url = page.get("links", {}).get("next")
    return ids


def main(argv: list[str]) -> int:
    if argv[:1] == ["list"]:
        print("\n".join(_development_now()))
        return 0
    if len(argv) == 2 and argv[0] == "revoke-new":
        with open(argv[1], encoding="utf-8") as f:
            before = {line.strip() for line in f if line.strip()}
        gone = new_ones(before, _development_now())
        for cid in gone:
            _call("DELETE", f"{API}/{cid}")
        print(f"revoked {len(gone)} development certificate(s) made by this run")
        return 0
    print(__doc__, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
