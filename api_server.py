"""Minimal stdlib HTTP API for the LifeGuard AI retrieval prototype."""
from http.server import BaseHTTPRequestHandler, HTTPServer
import json, os
from rag_engine import answer

HOST = os.environ.get('HOST', '0.0.0.0')
PORT = int(os.environ.get('PORT', '8000'))
ALLOWED_ORIGIN = os.environ.get('ALLOWED_ORIGIN', 'https://garjevitthal.github.io')

class Handler(BaseHTTPRequestHandler):
    def _send(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False).encode('utf-8')
        self.send_response(status)
        self.send_header('Content-Type', 'application/json; charset=utf-8')
        self.send_header('Content-Length', str(len(body)))
        self.send_header('Access-Control-Allow-Origin', ALLOWED_ORIGIN)
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type')
        self.end_headers()
        self.wfile.write(body)

    def do_OPTIONS(self):
        self._send(204, {})

    def do_GET(self):
        if self.path == '/health':
            self._send(200, {'name': 'LifeGuard AI RAG', 'status': 'healthy', 'engine': 'hybrid-retrieval-prototype'})
        else:
            self._send(404, {'error': 'Not found'})

    def do_POST(self):
        if self.path != '/api/ask':
            self._send(404, {'error': 'Not found'})
            return
        try:
            size = int(self.headers.get('Content-Length', '0'))
            if size < 1 or size > 12000:
                self._send(400, {'error': 'Request body must be between 1 and 12000 bytes'})
                return
            payload = json.loads(self.rfile.read(size).decode('utf-8'))
            query = payload.get('question') if isinstance(payload, dict) else None
            if not isinstance(query, str) or not query.strip() or len(query) > 2000:
                self._send(400, {'error': 'Provide a question string (1-2000 characters)'})
                return
            self._send(200, answer(query.strip()))
        except (ValueError, UnicodeDecodeError, json.JSONDecodeError):
            self._send(400, {'error': 'Invalid JSON request'})
        except Exception:
            self._send(500, {'error': 'Internal server error'})

    def log_message(self, fmt, *args):
        # Avoid logging user questions or request bodies.
        print('%s - %s' % (self.address_string(), fmt % args))

if __name__ == '__main__':
    print(f'LifeGuard AI RAG API listening on {HOST}:{PORT}')
    HTTPServer((HOST, PORT), Handler).serve_forever()
