#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
mvn -B verify
mkdir -p build
cat data/snapshot/kazan.pbf.part-* > build/kazan.osm.pbf
cat data/codificator-geo.json.gz.part-* | gzip -dc > build/codificator.json
printf '%s  %s\n' '7faecd07e8c6cbf1f431dc2e9b9761ab7f1cf9725ed952f46fca4b7ec8df4fa8' build/kazan.osm.pbf '2e907fc077d4d763932e1f673c29d0d02526de52ca68f3a75fe2f9a3719beb17' build/codificator.json | sha256sum -c -
java -Xmx5g -Djava.awt.headless=true -jar target/aybolit.jar build/kazan.osm.pbf build/codificator.json data build/pages "${1:-16}"
cp data/upstream.json build/pages/upstream.json
sha256sum data/facilities.json data/territories-raw.json data/upstream.json > build/pages/input-sha256.txt
