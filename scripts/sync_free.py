"""Build the public free list from a single private HTTPS subscription."""
import base64
import json
import os
import re
import sys
import urllib.parse
import urllib.request
from pathlib import Path

LIMIT = 2 * 1024 * 1024
LINK = re.compile(r"(?:vless|vmess|trojan|ss|hysteria2|hy2|socks|socks5)://\S+", re.I)


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None


def public_links(data, source):
    if not data or len(data) > LIMIT:
        raise ValueError()
    if b"://" not in data:
        raw = b"".join(data.split())
        data = base64.b64decode(raw + b"=" * (-len(raw) % 4), altchars=b"-_", validate=True)
    links = []
    # Only public node URIs are allowed. Never copy subscription metadata, comments or nested URLs.
    for line in data.decode("utf-8-sig").splitlines():
        line = line.strip()
        if not LINK.fullmatch(line):
            continue
        decoded = urllib.parse.unquote(line)
        if line.lower().startswith("vmess://") and "@" not in line:
            encoded = line.split("://", 1)[1].split("#", 1)[0]
            raw = base64.urlsafe_b64decode(encoded + "=" * (-len(encoded) % 4))
            vmess = json.loads(raw)
            if not isinstance(vmess, dict) or not vmess.get("id") or not vmess.get("add"):
                raise ValueError()
            decoded += json.dumps(vmess, ensure_ascii=False)
        if source in decoded or re.search(r"https?://", decoded, re.I):
            raise ValueError()
        links.append(line)
    if not links:
        raise ValueError()
    return "\n".join(dict.fromkeys(links)) + "\n"


def sync():
    source = os.environ.get("NORA_FREE_SUBSCRIPTION_URL", "").strip()
    if not source:
        print("No free source configured. Keeping the current catalog.")
        return
    url = urllib.parse.urlsplit(source)
    if url.scheme != "https" or not url.hostname or url.username or url.password:
        raise ValueError()
    path = Path("config/free-configs.json")
    catalog = json.loads(path.read_text(encoding="utf-8-sig"))
    entries = catalog["sources"]
    if catalog["schemaVersion"] != 1 or len(entries) > 1:
        raise ValueError()
    source_id = entries[0]["id"] if entries else "main"
    if not re.fullmatch(r"[a-zA-Z0-9._-]{1,64}", source_id):
        raise ValueError()
    req = urllib.request.Request(source, headers={"User-Agent": "Nora Android Client"})
    with urllib.request.build_opener(NoRedirect).open(req, timeout=30) as response:
        if response.status != 200:
            raise ValueError()
        data = public_links(response.read(LIMIT + 1), source)
    destination = "https://raw.githubusercontent.com/" + os.environ["GITHUB_REPOSITORY"] + "/main/config/free.txt"
    if source == destination:
        raise ValueError()
    public = {"schemaVersion": 1, "sources": [{"id": source_id, "name": "Nora VPN", "url": destination}]}
    Path("config/free.txt").write_text(data, encoding="utf-8")
    path.write_text(json.dumps(public, indent=2) + "\n", encoding="utf-8")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        print("ready=true", file=output)


if __name__ == "__main__":
    try:
        sync()
    except Exception:
        # HTTP exceptions and parsing errors can contain the source URL or credentials.
        sys.exit("Free list was not published. Check the HTTPS secret and the share-link feed.")
