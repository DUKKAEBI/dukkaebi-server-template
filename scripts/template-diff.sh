#!/usr/bin/env bash
# Print the changes between two rendered versions. The service checkout is read-only.
set -euo pipefail

if [[ $# -lt 1 || $# -gt 2 ]]; then
  echo "usage: template-diff.sh <service-directory> [new-template-tag-or-commit]" >&2
  exit 2
fi

template_dir="$(cd "$(dirname "$0")/.." && pwd)"

# Generated builds run in a staging directory, so resolve the sibling library here.
if [[ -z "${DUKKAEBI_COMMON_DIR:-}" && -f "$template_dir/../dukkaebi-common/settings.gradle.kts" ]]; then
  export DUKKAEBI_COMMON_DIR="$(cd "$template_dir/../dukkaebi-common" && pwd -P)"
fi
metadata="$1/.dukkaebi-template"
if [[ ! -f "$metadata" ]]; then
  echo "No template baseline found in $1. See the template README for existing services." >&2
  exit 1
fi
base="$(git config --file "$metadata" --get template.revision)"
service="$(git config --file "$metadata" --get template.service)"
port="$(git config --file "$metadata" --get template.port)"
features="$(git config --file "$metadata" --get template.features)"
resolve_commit() { git -C "$template_dir" rev-parse --verify --end-of-options "$1^{commit}"; }
base="$(resolve_commit "$base")"
target="$(resolve_commit "${2:-HEAD}")"
[[ "$base" != "$target" ]] || exit 0

scratch="$(mktemp -d "${TMPDIR:-/tmp}/dukkaebi-template-diff.XXXXXXXX")"
trap 'rm -rf -- "$scratch"' EXIT
git clone --quiet --local --no-checkout "$template_dir" "$scratch/template"
render() {
  local revision="$1" destination="$2"
  git -C "$scratch/template" checkout --quiet --detach "$revision"
  set -- "$service" "$port" --out "$scratch/output"
  if [[ -n "$features" ]]; then set -- "$@" --with "$features"; fi
  "$scratch/template/scripts/new-service.sh" "$@" >&2
  mv "$scratch/output/dukkaebi-$service-service" "$scratch/$destination"
  rm -rf -- "$scratch/$destination/.git"
  # Copier owns these files, including when comparing pre-Copier revisions.
  (cd "$scratch/$destination" && rm -f .copier-answers.yml .gitignore .dockerignore renovate.json)
}
render "$base" before
render "$target" after

# -p2 strips a/before/ and b/after/ when the patch is applied in a service.
cd "$scratch"
result=0
git diff --no-index --no-ext-diff --no-color --no-renames --binary --src-prefix=a/ --dst-prefix=b/ -- before after || result=$?
if (( result > 1 )); then exit "$result"; fi
