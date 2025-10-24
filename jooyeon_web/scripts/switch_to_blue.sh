set -euo pipefail

UPSTREAM="./nginx/conf.d/upstream_active.conf"
WEBROOT="./webroot"

echo "[+] Switching backend to BLUE"

cat > "${UPSTREAM}" <<'EOF'
upstream backend_active {
    server backend_blue:8080;
    keepalive 32;
}
EOF

ln -sfn "${WEBROOT}/blue" "${WEBROOT}/current"

echo "[+] Done. Please reload nginx container: docker exec nginx nginx -s reload"
