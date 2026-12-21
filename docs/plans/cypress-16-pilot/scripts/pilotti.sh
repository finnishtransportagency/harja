#!/usr/bin/env bash
set -euo pipefail

# NVM alustetaan ennen kuin ajokääre vaihtaa HOME:n projektin sisälle.
if ! command -v node >/dev/null 2>&1; then
  if [[ -r "${NVM_DIR:-$HOME/.nvm}/nvm.sh" ]]; then
    source "${NVM_DIR:-$HOME/.nvm}/nvm.sh"
  fi
fi

if ! command -v node >/dev/null 2>&1; then
  printf '%s\n' 'Node.js puuttuu. Valmistele projektin Node-ympäristö ennen ajoa.' >&2
  exit 1
fi

export TMPDIR="${TMPDIR:-/tmp}"
skriptihakemisto="${BASH_SOURCE[0]%/*}"

if [[ "$skriptihakemisto" == "${BASH_SOURCE[0]}" ]]; then
  skriptihakemisto=.
fi

cd "$skriptihakemisto/../../../.."

exec node "$PWD/docs/plans/cypress-16-pilot/scripts/pilotti.cjs" "$@"
