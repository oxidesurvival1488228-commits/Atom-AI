# Sculta Bridge setup for Atom AI

Atom AI does not launch desktop `npx` or stdio MCP processes inside Android. The app uses Sculta's optional HTTP worker through a small HTTPS client.

## 1. Build the Sculta HTTP worker

On a Linux host you control:

```bash
git clone https://github.com/wrong-nebula/sculta.git
cd sculta
cargo build --release -p sculta-server
```

Run the service bound to loopback so it is not directly reachable from the network:

```bash
./target/release/sculta-server --bind 127.0.0.1:8080 --workers 2
```

The service exposes `GET /health`, `GET /spec`, `POST /v1/eval`, and `POST /v1/process`.

## 2. Provide private HTTPS access

The Sculta HTTP worker does not implement authentication or TLS itself. Keep it bound to loopback and expose it only through a TLS reverse proxy reachable over a private VPN (for example, a device-only WireGuard/Tailscale network). Restrict access at the proxy/firewall. Do not publish the raw worker port to the public internet.

The Atom client accepts HTTPS URLs only. It currently does not support Basic Auth or arbitrary custom authorization headers; use a private VPN or gateway policy that does not require browser-style login.

## 3. Configure Atom AI

1. Open **Atom Studio · 3D**.
2. Enter the HTTPS base URL of the reverse proxy, without a trailing path such as `/health`.
3. Tap **Проверить соединение**. The expected health response contains `status: ok`, a version and worker count.
4. Edit the Sculta-Pipe sample or ask Atom Code to create a 3D model after the server is configured.
5. Save the GLB through Android's document picker. Agent-generated artifacts can be exported from the same screen.

## 4. Safety and output validation

- Atom sends `strict: true` for GLB and PNG exports.
- GLB output is capped at 64 MiB and checked for the GLB magic header.
- The app rejects output unless Sculta reports a watertight mesh and zero non-manifold edges.
- PNG previews are capped at 16 MiB.
- Sculta server disables host filesystem imports; scripts cannot read arbitrary files from the worker host.
- Generated files remain in Atom's private app storage until the user exports them.

## 5. Licensing

Sculta is distributed under **GPL-3.0-or-later**. This integration calls a separately hosted Sculta service and does not bundle Sculta binaries into the Atom APK. Review the license and distribution model before bundling or redistributing Sculta components.

Official sources:
- https://github.com/wrong-nebula/sculta
- https://github.com/wrong-nebula/sculta/blob/main/docs/reference/apis.md
- https://github.com/wrong-nebula/sculta/blob/main/docs/agent-setup.md
