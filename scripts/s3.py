#!/usr/bin/env python3
"""Minimalny klient S3-compatible (SigV4, tylko stdlib) do backupów.

Działa z AWS S3, Cloudflare R2, Backblaze B2 (S3 API), MinIO i Oracle
Object Storage (S3 compatibility). Sekrety wyłącznie z env:
  BACKUP_S3_ENDPOINT   np. https://<account>.r2.cloudflarestorage.com
                       (puste = AWS, https://s3.<region>.amazonaws.com)
  BACKUP_S3_BUCKET, BACKUP_S3_REGION (domyślnie auto/us-east-1)
  BACKUP_S3_ACCESS_KEY, BACKUP_S3_SECRET_KEY

Użycie:
  s3.py put <plik> <klucz>
  s3.py get <klucz> <plik>
  s3.py list <prefix>            # linie: klucz<TAB>rozmiar<TAB>data ISO
  s3.py delete <klucz>
  s3.py prune <prefix> <dni>     # usuwa obiekty starsze niż N dni
"""
import hashlib
import hmac
import os
import sys
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone


def config():
    endpoint = os.environ.get("BACKUP_S3_ENDPOINT", "").rstrip("/")
    region = os.environ.get("BACKUP_S3_REGION", "") or "us-east-1"
    bucket = os.environ.get("BACKUP_S3_BUCKET", "")
    access = os.environ.get("BACKUP_S3_ACCESS_KEY", "")
    secret = os.environ.get("BACKUP_S3_SECRET_KEY", "")
    if not bucket or not access or not secret:
        raise SystemExit(
            "Brak BACKUP_S3_BUCKET / BACKUP_S3_ACCESS_KEY / BACKUP_S3_SECRET_KEY w env"
        )
    if not endpoint:
        endpoint = f"https://s3.{region}.amazonaws.com"
    return endpoint, region, bucket, access, secret


def _sign(key, message):
    return hmac.new(key, message.encode(), hashlib.sha256).digest()


def request(method, key, body=b"", query=""):
    endpoint, region, bucket, access, secret = config()
    host = urllib.parse.urlparse(endpoint).netloc
    path = "/" + bucket + ("/" + urllib.parse.quote(key, safe="/") if key else "")
    now = datetime.now(timezone.utc)
    amz_date = now.strftime("%Y%m%dT%H%M%SZ")
    date_stamp = now.strftime("%Y%m%d")
    payload_hash = hashlib.sha256(body).hexdigest()
    canonical_headers = (
        f"host:{host}\n"
        f"x-amz-content-sha256:{payload_hash}\n"
        f"x-amz-date:{amz_date}\n"
    )
    signed_headers = "host;x-amz-content-sha256;x-amz-date"
    canonical_request = "\n".join(
        [method, path, query, canonical_headers, signed_headers, payload_hash]
    )
    scope = f"{date_stamp}/{region}/s3/aws4_request"
    string_to_sign = "\n".join(
        [
            "AWS4-HMAC-SHA256",
            amz_date,
            scope,
            hashlib.sha256(canonical_request.encode()).hexdigest(),
        ]
    )
    signing_key = _sign(
        _sign(_sign(_sign(("AWS4" + secret).encode(), date_stamp), region), "s3"),
        "aws4_request",
    )
    signature = hmac.new(
        signing_key, string_to_sign.encode(), hashlib.sha256
    ).hexdigest()
    url = endpoint + path + (("?" + query) if query else "")
    req = urllib.request.Request(url, data=body if method in ("PUT", "POST") else None, method=method)
    req.add_header("x-amz-content-sha256", payload_hash)
    req.add_header("x-amz-date", amz_date)
    req.add_header(
        "Authorization",
        f"AWS4-HMAC-SHA256 Credential={access}/{scope}, "
        f"SignedHeaders={signed_headers}, Signature={signature}",
    )
    try:
        with urllib.request.urlopen(req, timeout=120) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as err:
        detail = err.read().decode(errors="replace")[:500]
        raise SystemExit(f"S3 {method} {key}: HTTP {err.code} {detail}")


def list_objects(prefix):
    query = urllib.parse.urlencode({"list-type": "2", "prefix": prefix})
    _, body = request("GET", "", query=query)
    root = ET.fromstring(body)
    ns = {"s3": "http://s3.amazonaws.com/doc/2006-03-01/"}
    rows = []
    for item in root.findall("s3:Contents", ns):
        key = item.findtext("s3:Key", "", ns)
        size = item.findtext("s3:Size", "0", ns)
        modified = item.findtext("s3:LastModified", "", ns)
        rows.append((key, int(size), modified))
    return rows


def main(argv):
    if len(argv) < 2:
        raise SystemExit(__doc__)
    command = argv[1]
    if command == "put":
        with open(argv[2], "rb") as handle:
            data = handle.read()
        request("PUT", argv[3], body=data)
        print(f"OK put {argv[3]} ({len(data)} B)")
    elif command == "get":
        _, data = request("GET", argv[2])
        with open(argv[3], "wb") as handle:
            handle.write(data)
        print(f"OK get {argv[2]} ({len(data)} B)")
    elif command == "list":
        for key, size, modified in list_objects(argv[2] if len(argv) > 2 else ""):
            print(f"{key}\t{size}\t{modified}")
    elif command == "delete":
        request("DELETE", argv[2])
        print(f"OK delete {argv[2]}")
    elif command == "prune":
        prefix, days = argv[2], int(argv[3])
        cutoff = datetime.now(timezone.utc) - timedelta(days=days)
        removed = 0
        for key, _size, modified in list_objects(prefix):
            try:
                when = datetime.fromisoformat(modified.replace("Z", "+00:00"))
            except ValueError:
                continue
            if when < cutoff:
                request("DELETE", key)
                removed += 1
                print(f"prune {key} ({modified})")
        print(f"OK prune: usunięto {removed} obiektów starszych niż {days} dni")
    else:
        raise SystemExit(f"Nieznana komenda: {command}")


if __name__ == "__main__":
    main(sys.argv)
