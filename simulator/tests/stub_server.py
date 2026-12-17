import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

TOKEN= "tok-123"


class StubServer:
    def __init__(self):
        self.requests= []
        self.answers= {}
        outer= self

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, *args):
                pass

            def _answer(self):
                length= int(self.headers.get("Content-Length") or 0)
                raw= self.rfile.read(length) if length else b""
                body= json.loads(raw) if raw else None
                outer.requests.append(
                    {"method": self.command, "path": self.path, "token": self.headers.get("X-XSRF-TOKEN"), "body": body})
                if self.command != "GET" and self.headers.get("X-XSRF-TOKEN") != TOKEN:
                    return self._send(403, None)
                status, payload= outer.answers.get((self.command, self.path), (200, None))
                self._send(status, payload)

            def _send(self, status, payload):
                data= b"" if payload is None else json.dumps(payload).encode()
                self.send_response(status)
                if self.command == "GET" and self.path == "/api/clients":
                    self.send_header("Set-Cookie", f"XSRF-TOKEN={TOKEN}; Path=/")
                if data:
                    self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            do_GET= do_POST= do_PUT= do_DELETE= _answer

        self._server= ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.url= f"http://127.0.0.1:{self._server.server_address[1]}"
        threading.Thread(target=self._server.serve_forever, daemon=True).start()

    def answer(self, method, path, status, payload=None):
        self.answers[(method, path)]= (status, payload)

    def close(self):
        self._server.shutdown()
        self._server.server_close()
