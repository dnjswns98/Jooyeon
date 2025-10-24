set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
docker build -t jooyeon-backend:latest -f "$ROOT/jooyeon_backend/Dockerfile" "$ROOT/jooyeon_backend"
echo "backend image -> jooyeon-backend:latest 빌드 완료"
