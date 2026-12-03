#!/usr/bin/env bash
set -euo pipefail

# Run this script once on an Ubuntu 22.04/24.04 Azure VM to install Docker,
# generate cryptographic secrets, and launch MindSpace with automatic HTTPS.

APP_DIR="${APP_DIR:-$HOME/mindspace}"
REPO_URL="${REPO_URL:-https://github.com/Priyanshav/mindspace.git}"

echo "=== 1. Ensuring 2 GB swap space ==="
if ! swapon --show | grep -q '/swapfile'; then
  sudo fallocate -l 2G /swapfile || sudo dd if=/dev/zero of=/swapfile bs=1M count=2048
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab >/dev/null
fi

echo "=== 2. Installing Docker & Compose plugin ==="
if ! command -v docker >/dev/null 2>&1; then
  sudo apt-get update -y
  sudo apt-get install -y ca-certificates curl git openssl
  curl -fsSL https://get.docker.com | sudo sh
  sudo usermod -aG docker "$USER"
fi

echo "=== 3. Cloning/updating MindSpace repository ==="
if [ ! -d "$APP_DIR/.git" ]; then
  git clone "$REPO_URL" "$APP_DIR"
else
  git -C "$APP_DIR" pull --ff-only
fi

cd "$APP_DIR"

ENV_FILE="$APP_DIR/deploy/azure/.env.azure"
if [ ! -f "$ENV_FILE" ]; then
  PUBLIC_IP="$(curl -fsS https://api.ipify.org || curl -fsS https://ifconfig.me)"
  APP_DOMAIN="${APP_DOMAIN:-${PUBLIC_IP}.sslip.io}"
  POSTGRES_PASSWORD="$(openssl rand -hex 24)"
  JWT_SECRET="$(openssl rand -base64 48 | tr -d '\n')"
  FIELD_ENCRYPTION_KEY="$(openssl rand -base64 32 | tr -d '\n')"
  STORAGE_LOCAL_SIGNING_SECRET="$(openssl rand -hex 32)"

  umask 077
  cat > "$ENV_FILE" <<EOF
APP_DOMAIN=$APP_DOMAIN
POSTGRES_PASSWORD=$POSTGRES_PASSWORD
JWT_SECRET=$JWT_SECRET
FIELD_ENCRYPTION_KEY=$FIELD_ENCRYPTION_KEY
STORAGE_LOCAL_SIGNING_SECRET=$STORAGE_LOCAL_SIGNING_SECRET
EOF
  echo "Generated $ENV_FILE for domain: https://$APP_DOMAIN"
else
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi

echo "=== 4. Building and starting MindSpace stack ==="
sudo docker compose --env-file "$ENV_FILE" -f deploy/azure/docker-compose.azure.yml up -d --build
sudo docker image prune -f >/dev/null || true

echo ""
echo "MindSpace is starting at: https://$APP_DOMAIN"
echo "Wait ~30s for Spring Boot + Let's Encrypt certificate, then check:"
echo "  curl -fsS https://$APP_DOMAIN/api/plans"
