#!/usr/bin/env bash
# Generate a new Dukkaebi service repo (LOCAL only: git init, no remote) from this template.
#
#   scripts/new-service.sh <service> <port> [--with amqp,restclient] [--out <dir>]
#
#   <service>   short lowercase name, e.g. user  -> repo dukkaebi-user-service, package com.ducami.user
#   <port>      HTTP port, e.g. 8081
set -euo pipefail

SERVICE="${1:?usage: new-service.sh <service> <port> [--with amqp,restclient] [--out dir]}"
PORT="${2:?port required}"
shift 2
WITH=""
OUT="$(cd "$(dirname "$0")/../.." && pwd)"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --with) WITH="$2"; shift 2 ;;
    --out) OUT="$2"; shift 2 ;;
    *) echo "unknown arg $1" >&2; exit 1 ;;
  esac
done
[[ "$SERVICE" =~ ^[a-z]+$ ]] || { echo "service must be [a-z]+" >&2; exit 1; }

TEMPLATE_DIR="$(cd "$(dirname "$0")/.." && pwd)"
CAP="$(tr '[:lower:]' '[:upper:]' <<<"${SERVICE:0:1}")${SERVICE:1}"
DEST="$OUT/dukkaebi-$SERVICE-service"
[[ -e "$DEST" ]] && { echo "$DEST already exists" >&2; exit 1; }

mkdir -p "$DEST"
tar -C "$TEMPLATE_DIR" \
  --exclude=.git --exclude=build --exclude=.gradle --exclude=.env --exclude='.env.*' \
  --exclude=scripts/new-service.sh -cf - . | tar -C "$DEST" -xf -
cp "$TEMPLATE_DIR/.env.example" "$DEST/.env.example"

# rename package directories
for root in main test; do
  d="$DEST/src/$root/java/com/ducami"
  [[ -d "$d/template" ]] && mv "$d/template" "$d/$SERVICE"
done
mv "$DEST/src/main/java/com/ducami/$SERVICE/TemplateApplication.java" \
   "$DEST/src/main/java/com/ducami/$SERVICE/${CAP}Application.java"

# rewrite contents
grep -rlE 'template|Template|TEMPLATE_PORT' "$DEST" --exclude-dir=.git --exclude-dir=gradle --exclude=gradlew --exclude='*.jar' --exclude=README.md --exclude-dir=docs \
  | while read -r f; do
      sed -i -e "s/TEMPLATE_PORT/$PORT/g" -e "s/Template/$CAP/g" -e "s/template/$SERVICE/g" "$f"
    done

# optional features
IFS=',' read -ra FEATURES <<<"$WITH"
for feat in "${FEATURES[@]}"; do
  [[ -z "$feat" ]] && continue
  sed -i "s#^    // \(implementation(.*) // @$feat\)\$#    \1#" "$DEST/build.gradle.kts"
  if [[ "$feat" == "amqp" ]]; then
    cat >> "$DEST/src/main/resources/application.yml" <<'YML'

# RabbitMQ (credentials from environment, no defaults)
---
spring:
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USER}
    password: ${RABBITMQ_PASSWORD}
YML
  fi
done

cat > "$DEST/README.md" <<EOT
# dukkaebi-$SERVICE-service

Port \`$PORT\` · package \`com.ducami.$SERVICE\` · generated from \`dukkaebi-spring-template\`.
Architecture/convention rules: [docs/CONVENTIONS.md](docs/CONVENTIONS.md) (enforced by ArchUnit).

\`\`\`bash
cp .env.example .env      # fill in secrets (git-ignored)
./gradlew build           # spotless + compile + tests (incl. ArchUnit)
scripts/run-local.sh      # exports .env, then bootRun
\`\`\`
EOT

cd "$DEST"
git init -q -b main
git config user.name "dukkaebi-local"
git config user.email "dukkaebi-local@localhost"
echo "created $DEST (local git repo, no remote)"
