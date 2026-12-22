#!/usr/bin/env bash
# Exercise the generator as a service developer would, then build both generated projects.
set -euo pipefail

template_dir="$(cd "$(dirname "$0")/.." && pwd -P)"

# Generated builds run in a staging directory, so resolve the sibling library here.
if [[ -z "${DUKKAEBI_COMMON_DIR:-}" && -f "$template_dir/../dukkaebi-common/settings.gradle.kts" ]]; then
  export DUKKAEBI_COMMON_DIR="$(cd "$template_dir/../dukkaebi-common" && pwd -P)"
fi
generate="$template_dir/scripts/new-service.sh"
revision="$(git -C "$template_dir" rev-parse HEAD)"
scratch="$(mktemp -d "${TMPDIR:-/tmp}/dukkaebi-template-test.XXXXXXXX")"
trap 'rm -rf -- "$scratch"' EXIT
output="$scratch/generated services"

fail() { echo "Template test failed: $*" >&2; exit 1; }

expect_rejection() {
  if "$generate" "$@" --out "$output"; then
    fail "generator accepted: $*"
  fi
}

check_metadata() {
  local file="$1/.dukkaebi-template" key="$2" expected="$3" actual
  actual="$(git config --file "$file" --get "template.$key")" || fail "missing template.$key in $file"
  [[ "$actual" == "$expected" ]] || fail "unexpected template.$key in $file"
}

check_service() {
  local name="$1" port="$2" features="$3" repo="$output/dukkaebi-$1-service"
  local security="$repo/src/main/java/com/ducami/$name/infra/security/config"
  [[ -f "$security/SecurityConfig.java" && -f "$security/PathConfig.java" ]] ||
    fail "missing service security configuration"
  grep -Fq "com/ducami/$name/infra/security/config/PathConfig.java" "$repo/README.md" ||
    fail "generated README does not link to this service's path rules"
  grep -Fq 'RedisJwtAuthenticationConverter' "$security/SecurityConfig.java" ||
    fail "generated service does not check revoked logins"
  grep -Fxq 'REDIS_USERNAME=reader' "$repo/.env.example" ||
    fail "generated service does not use a read-only Redis account"
  grep -Fxq "_commit: \"$revision\"" "$repo/.copier-answers.yml" || fail "wrong Copier baseline"
  for file in .gitignore .dockerignore renovate.json; do
    git -C "$template_dir" show "$revision:$file" | cmp - "$repo/$file" || fail "unexpected $file"
  done
  [[ ! -e "$repo/service-config" && ! -e "$repo/copier.yml" ]] || fail "Copier source leaked"
  check_metadata "$repo" revision "$revision"
  check_metadata "$repo" service "$name"
  check_metadata "$repo" port "$port"
  check_metadata "$repo" features "$features"
  grep -Fxq "SERVER_PORT=$port" "$repo/.env.example" || fail "incorrect port in .env.example"
  grep -Fxq "EXPOSE $port" "$repo/Dockerfile" || fail "incorrect Docker port"
  [[ -d "$repo/.git" && -d "$repo/src/main/java/com/ducami/$name" ]] || fail "missing repository or package"
  [[ ! -e "$repo/build" && ! -e "$repo/.gradle" ]] || fail "generated project contains Gradle output"
  [[ -f "$repo/.github/workflows/ci.yml" ]] || fail "generated project has no service CI"
  [[ ! -e "$repo/.github/workflows/template.yml" && ! -e "$repo/scripts/test-template.sh" ]] ||
    fail "template-only CI was copied to a service"
}

"$generate" user 8081 --out "$output"
# A longer application class name changes where Google Java Format wraps a line.
"$generate" notificationscheduler 8082 --with amqp,restclient --out "$output"
check_service user 8081 ""
check_service notificationscheduler 8082 amqp,restclient

basic="$output/dukkaebi-user-service"
messaging="$output/dukkaebi-notificationscheduler-service"
check_optional_dependency() {
  local dependency="$1" pattern="^[[:space:]]*implementation\(\"$1[\":]"
  if grep -Eq "$pattern" "$basic/build.gradle.kts"; then
    fail "default project enables $dependency"
  fi
  grep -Eq "$pattern" "$messaging/build.gradle.kts" || fail "missing $dependency in generated project"
}
check_optional_dependency 'com\.ducami:common-rabbitmq'
check_optional_dependency 'org\.springframework\.boot:spring-boot-starter-restclient'
[[ ! -e "$basic/src/main/resources/application-rabbitmq.yml" ]] || fail "default project enables RabbitMQ"
grep -Fxq 'SPRING_PROFILES_ACTIVE=local,rabbitmq' "$messaging/.env.example" ||
  fail "missing RabbitMQ profile"
grep -Eq '^[[:space:]]+rabbitmq:' "$messaging/src/main/resources/application-rabbitmq.yml" ||
  fail "missing RabbitMQ configuration"

echo 'service-owned content' > "$basic/README.md"
expect_rejection user 8081
grep -Fxq 'service-owned content' "$basic/README.md" || fail "existing project was overwritten"
expect_rejection invalid 65536
expect_rejection invalid 8083 --with unknown
[[ ! -e "$output/dukkaebi-invalid-service" ]] || fail "invalid invocation left a project behind"

for repo in "$basic" "$messaging"; do
  (cd "$repo" && ./gradlew --no-daemon check bootJar "$@")
  [[ -s "$repo/build/libs/app.jar" ]] || fail "missing executable jar for $repo"
done
