#!/usr/bin/env bash
set -euo pipefail

repo_root=$(cd "$(dirname "$0")/.." && pwd)
cd "$repo_root"

output_dir=${1:-../apidoc-v2}
output_dir=$(mkdir -p "$output_dir" && cd "$output_dir" && pwd)
package_version=5.36.0
working_dir="$output_dir/.swagger-ui-package"
package_archive="$working_dir/swagger-ui-dist-$package_version.tgz"

rm -rf "$output_dir"
mkdir -p "$output_dir/api-v2" "$working_dir"

npx --yes --package @redocly/cli@1.34.0 \
  redocly bundle resources/api-v2/openapi.yaml \
  --output "$output_dir/api-v2/openapi-bundled.yaml"

npm pack --silent "swagger-ui-dist@$package_version" \
  --pack-destination "$working_dir" >/dev/null
tar -xzf "$package_archive" -C "$working_dir" --strip-components=1

static_files=(
  index.html
  index.css
  swagger-ui.css
  swagger-ui-bundle.js
  swagger-ui-standalone-preset.js
  favicon-16x16.png
  favicon-32x32.png
  oauth2-redirect.html
  oauth2-redirect.js
)
for file in "${static_files[@]}"; do
  cp "$working_dir/$file" "$output_dir/$file"
done
rm -rf "$working_dir"

cp tools/docker/openapi/swagger-initializer-gh-pages.js \
  "$output_dir/swagger-initializer.js"
cp -r resources/api-v2/schemas "$output_dir/api-v2/"

printf 'OpenAPI v2 -julkaisupaketti muodostettu kansioon %s.\n' "$output_dir"
