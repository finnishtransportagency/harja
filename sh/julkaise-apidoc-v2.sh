#!/usr/bin/env bash
set -euo pipefail

julkaisuhaara=gh-pages
nykyinen_haara=$(git rev-parse --abbrev-ref HEAD)

if [ "$nykyinen_haara" != "$julkaisuhaara" ]; then
  printf 'Aja tämä skripti gh-pages-haarassa. Nykyinen git-haara: %s\n' "$nykyinen_haara"
  exit 1
fi

lahde=${1:-../apidoc-v2}
if [ ! -d "$lahde" ]; then
  printf 'Julkaisupakettia ei löydy kansiosta %s. Muodosta se ensin ajamalla sh/muodosta-apidoc-v2.sh.\n' "$lahde"
  exit 1
fi

rm -rf apidoc-v2
cp -r "$lahde" apidoc-v2
git add -A apidoc-v2

if git diff --cached --quiet -- apidoc-v2; then
  echo 'apidoc-v2 ei muuttunut, mitään ei julkaistu.'
  exit 0
fi

git commit -m 'Päivitä Harja API v2 dokumentaatio'
git push
