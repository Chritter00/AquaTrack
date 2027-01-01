# AquaTrack Project Notes

## Docker Sync Server
- **Directory:** `X:\Docker\aquatrack`
- **Active files:**
  - `X:\Docker\aquatrack\public\index.html` — Web UI (bind-mounted via `./public:/app/public` in `docker-compose.yaml`)
  - `X:\Docker\aquatrack\server.js` — Node.js backend
  - `X:\Docker\aquatrack\docker-compose.yaml` — Docker Compose configuration (port `8112:8080`, data volume `./data:/app/data`)
- **Deploying backend changes:** `./public` is bind-mounted (updates immediately), while `server.js` is built into the container image. Whenever `server.js` or other non-mounted files change, run `docker compose up -d --build` in `X:\Docker\aquatrack` immediately without asking.

## Changelogs & Release Notes
- **Never mention Easter eggs:** Do not include or spoil any Easter eggs in future changelogs, release notes, or "What's New" entries.

