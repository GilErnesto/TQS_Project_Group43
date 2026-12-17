import json
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from http.cookiejar import CookieJar

TIMEOUT_SECONDS= 10


def emit(entry):
    print(json.dumps(entry, separators=(",", ":")), flush=True)


def decode(raw):
    try:
        return json.loads(raw) if raw else None
    except ValueError:
        return None


class Api:
    def __init__(self, base_url, actor, log=emit):
        self._base= base_url.rstrip("/")
        self._actor= actor
        self._log= log
        self._jar= CookieJar()
        self._opener= urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self._jar))

    def call(self, method, path, body=None):
        if method != "GET" and self._token() is None:
            self._send("GET", "/api/clients", None)
        return self._send(method, path, body)

    def _token(self):
        return next((cookie.value for cookie in self._jar if cookie.name == "XSRF-TOKEN"), None)

    def _send(self, method, path, body):
        headers= {"Content-Type": "application/json"}
        token= self._token()
        if token:
            headers["X-XSRF-TOKEN"]= token
        data= None if body is None else json.dumps(body).encode()
        request= urllib.request.Request(self._base + path, data=data, method=method, headers=headers)
        started= time.monotonic()
        error= None
        try:
            with self._opener.open(request, timeout=TIMEOUT_SECONDS) as response:
                status, answer= response.status, decode(response.read())
        except urllib.error.HTTPError as refusal:
            status, answer= refusal.code, decode(refusal.read())
        except OSError as failure:
            status, answer, error= 0, None, str(failure)
        entry= {
            "at": datetime.now(timezone.utc).isoformat(timespec="seconds"),
            "actor": self._actor,
            "method": method,
            "path": path,
            "status": status,
            "ms": round((time.monotonic() - started) * 1000),
        }
        if error:
            entry["error"]= error
        self._log(entry)
        return status, answer
