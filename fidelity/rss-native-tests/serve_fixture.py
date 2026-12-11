"""Dependency-free, local-only RSS fixture. Run explicitly; stop with Ctrl+C.

Example: python serve_fixture.py --port 8789
For the Android emulator use http://10.0.2.2:8789/rss.xml (or adb reverse).
"""
import argparse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

RSS = b'''<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel><title>Native RSS fixture</title>
<item><guid>fixture-one</guid><title>Native article one</title>
<description>First paragraph. Read on the Sony Canvas.\nSecond paragraph remains local.</description>
<link>http://127.0.0.1/story-one</link><pubDate>Sat, 12 Dec 2026 10:00:00 GMT</pubDate></item>
<item><guid>fixture-two</guid><title>Native article two</title><description>Second cached article.</description></item>
</channel></rss>'''
ATOM = b'''<feed xmlns="http://www.w3.org/2005/Atom"><title>Native Atom fixture</title>
<entry><id>atom-one</id><title>Atom article one</title><updated>2026-12-12T10:00:00Z</updated>
<content type="xhtml"><div xmlns="http://www.w3.org/1999/xhtml"><p>Atom paragraph one.</p><p>Atom paragraph two.</p></div></content></entry></feed>'''
DTD = b'''<!DOCTYPE rss [<!ENTITY unsafe "not allowed">]><rss version="2.0"><channel><title>&unsafe;</title></channel></rss>'''


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == '/redirect':
            self.send_response(302)
            self.send_header('Location', '/rss.xml')
            self.end_headers()
            return
        data = {'/rss.xml': RSS, '/atom.xml': ATOM, '/unsafe.xml': DTD}.get(self.path)
        if data is None:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header('Content-Type', 'application/xml; charset=utf-8')
        self.send_header('Content-Length', str(len(data)))
        self.end_headers()
        self.wfile.write(data)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--port', type=int, default=8789)
    args = parser.parse_args()
    server = ThreadingHTTPServer(('127.0.0.1', args.port), Handler)
    print(f'RSS fixture on http://127.0.0.1:{args.port}/rss.xml', flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
