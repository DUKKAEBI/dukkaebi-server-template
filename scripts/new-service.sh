#!/usr/bin/env bash
# Generate a local service from the checked-out template commit. No remote is configured.
# Usage: scripts/new-service.sh <service> <port> [--with amqp,restclient] [--out <dir>]
set -euo pipefail

fail() { echo "$*" >&2; exit 1; }

[[ $# -ge 2 ]] || fail "usage: new-service.sh <service> <port> [--with amqp,restclient] [--out dir]"
SERVICE="$1"
PORT="$2"
shift 2
[[ "$SERVICE" =~ ^[a-z]+$ ]] || fail "service must be [a-z]+"
case "$SERVICE" in
  abstract|assert|boolean|break|byte|case|catch|char|class|const|continue|default|do|double|else|enum|extends|false|final|finally|float|for|goto|if|implements|import|instanceof|int|interface|long|native|new|null|package|private|protected|public|return|short|static|strictfp|super|switch|synchronized|this|throw|throws|transient|true|try|void|volatile|while)
    fail "service must be a valid Java package name" ;;
esac
[[ "$PORT" =~ ^[0-9]{1,5}$ ]] || fail "port must be a number from 1 to 65535"
PORT=$((10#$PORT))
(( PORT > 0 && PORT <= 65535 )) || fail "port must be a number from 1 to 65535"

TEMPLATE_DIR="$(cd "$(dirname "$0")/.." && pwd -P)"
OUT="$(dirname "$TEMPLATE_DIR")"

# Generated builds run in a staging directory, so resolve the sibling library here.
if [[ -z "${DUKKAEBI_COMMON_DIR:-}" && -f "$OUT/dukkaebi-common/settings.gradle.kts" ]]; then
  export DUKKAEBI_COMMON_DIR="$(cd "$OUT/dukkaebi-common" && pwd -P)"
fi
WITH=""
while (( $# )); do
  case "$1" in
    --with)
      [[ $# -ge 2 && "$2" =~ ^(amqp|restclient)(,(amqp|restclient))*$ ]] ||
        fail "--with expects a comma-separated list of amqp,restclient"
      [[ -z "$WITH" ]] || fail "--with may be specified only once"
      WITH="$2"
      ;;
    --out)
      [[ $# -ge 2 && -n "$2" && "$2" != --* ]] || fail "--out requires a directory"
      OUT="$2"
      ;;
    *) fail "unknown argument: $1" ;;
  esac
  shift 2
done

command -v copier >/dev/null || fail "Install Copier first: pipx install copier==9.19.1"
mkdir -p -- "$OUT"
OUT="$(cd -- "$OUT" && pwd -P)"
REPO_NAME="dukkaebi-$SERVICE-service"
DEST="$OUT/$REPO_NAME"
[[ ! -e "$DEST" && ! -L "$DEST" ]] || fail "$DEST already exists"

# Build on the destination filesystem; publish the completed repo with a single rename.
STAGE="$(mktemp -d "$OUT/.$REPO_NAME.XXXXXXXX")"
trap 'rm -rf -- "$STAGE"' EXIT
trap 'exit 129' HUP
trap 'exit 130' INT
trap 'exit 143' TERM
REPO="$STAGE/$REPO_NAME"
mkdir "$REPO"
REVISION="$(git -C "$TEMPLATE_DIR" rev-parse --verify HEAD)"
git -C "$TEMPLATE_DIR" archive "$REVISION" -- . \
  ':(exclude).gitignore' ':(exclude).dockerignore' ':(exclude)renovate.json' \
  ':(exclude)scripts/new-service.sh' ':(exclude,glob)**/.env' ':(exclude,glob)**/.env.*' \
  ':(exclude,glob)**/*.key' ':(exclude,glob)**/*.pem' | tar -xf - -C "$REPO"
git -C "$TEMPLATE_DIR" show "$REVISION:.env.example" > "$REPO/.env.example"

# Render only the shared settings, using the very same immutable revision.
copier copy --defaults --vcs-ref="$REVISION" "$TEMPLATE_DIR" "$REPO"

cd "$REPO"
CAP="$(tr '[:lower:]' '[:upper:]' <<<"${SERVICE:0:1}")${SERVICE:1}"
if [[ "$SERVICE" != template ]]; then
  for root in main test; do
    dir="src/$root/java/com/ducami"
    mv "$dir/template" "$dir/$SERVICE"
  done
  mv "src/main/java/com/ducami/$SERVICE/TemplateApplication.java" \
     "src/main/java/com/ducami/$SERVICE/${CAP}Application.java"
fi

# Redirect through a temporary file so BSD and GNU sed follow the same code path.
rewrite() {
  local file="$1"
  shift
  sed "$@" "$file" > "$STAGE/rendered"
  cat "$STAGE/rendered" > "$file"
}
rewrite .env.example -e "s/TEMPLATE_PORT/$PORT/g" -e "s/template_db/${SERVICE}_db/g" -e "s/template_svc/${SERVICE}_svc/g"
rewrite Dockerfile -e "s/TEMPLATE_PORT/$PORT/g"
rewrite settings.gradle.kts -e "s/dukkaebi-template-service/$REPO_NAME/g"
rewrite src/main/resources/application.yml -e "s/TEMPLATE_PORT/$PORT/g" -e "s/dukkaebi-template-service/$REPO_NAME/g" \
  -e "s/template_db/${SERVICE}_db/g" -e "s/template_svc/${SERVICE}_svc/g"
while IFS= read -r -d '' file; do
  rewrite "$file" -e "s/com\.ducami\.template/com.ducami.$SERVICE/g" -e "s/TemplateApplication/${CAP}Application/g"
done < <(find src -type f -name '*.java' -print0)

for feature in amqp restclient; do
  [[ ",$WITH," == *",$feature,"* ]] || continue
  rewrite build.gradle.kts -e "/\/\/ @$feature\$/s/^    \/\/ /    /"
done
if [[ ",$WITH," == *,amqp,* ]]; then
  rewrite .env.example -e 's/^SPRING_PROFILES_ACTIVE=local$/SPRING_PROFILES_ACTIVE=local,rabbitmq/'
  cat > src/main/resources/application-rabbitmq.yml <<'YML'
spring:
  rabbitmq:
    host: ${RABBITMQ_HOST:localhost}
    port: ${RABBITMQ_PORT:5672}
    username: ${RABBITMQ_USER}
    password: ${RABBITMQ_PASSWORD}
    connection-timeout: 2s

management:
  health:
    rabbit:
      enabled: true
YML
fi

cat > README.md <<EOT
# $REPO_NAME

Port \`$PORT\` · package \`com.ducami.$SERVICE\` · generated from \`dukkaebi-spring-template\`.
Architecture/convention rules: [docs/CONVENTIONS.md](docs/CONVENTIONS.md) (enforced by ArchUnit).

\`\`\`bash
cp .env.example .env      # fill in secrets (git-ignored)
./gradlew build           # spotless + compile + tests (incl. ArchUnit)
scripts/run-local.sh      # exports .env, then bootRun
\`\`\`

Gradle uses the sibling \`dukkaebi-common\` checkout when available. Standalone builds need
\`GITHUB_ACTOR\` and \`GITHUB_TOKEN\` with GitHub Packages read access. The service owns its filter chain in
[SecurityConfig](src/main/java/com/ducami/$SERVICE/infra/security/config/SecurityConfig.java) and its HTTP access rules in
[PathConfig](src/main/java/com/ducami/$SERVICE/infra/security/config/PathConfig.java).

After verifying a JWT, the service checks the login and its roles in Redis. Use the
\`reader\` account at \`localhost:16379\` for local development. Set \`REDIS_PASSWORD\`
to the infrastructure project's \`REDIS_READER_PASSWORD\` value.

\`\`\`bash
docker build --secret id=GITHUB_ACTOR --secret id=GITHUB_TOKEN -t $REPO_NAME .
\`\`\`
EOT

if [[ ",$WITH," == *,amqp,* ]]; then
  cat >> README.md <<'MD'

## RabbitMQ

Copy the `rabbitmq` profile and broker settings from `.env.example`. Publish an `EventSchema`
with Spring's `ApplicationEventPublisher` inside a transaction. The common listener sends
the event to `dukkaebi.events` after commit and uses `eventType()` as the routing key.
Consumer services declare their own queues and bindings.
MD
fi

# Renaming Java classes can change line wrapping even when the template passes Spotless.
./gradlew --quiet --project-cache-dir "$STAGE/gradle-cache" spotlessApply
rm -rf -- build

git config --file .dukkaebi-template template.revision "$REVISION"
git config --file .dukkaebi-template template.service "$SERVICE"
git config --file .dukkaebi-template template.port "$PORT"
git config --file .dukkaebi-template template.features "$WITH"
git init -q -b main

cd "$OUT"
mv -n "$REPO" "$OUT/"
[[ ! -d "$REPO" ]] || fail "$DEST already exists"
echo "created $DEST (local git repo, no remote)"
