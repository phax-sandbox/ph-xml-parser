#!/usr/bin/env bash
#
# Copyright (C) 2026 Philip Helger (www.helger.com)
# philip[at]helger[dot]com
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#         http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.
#
# Runs the benchmark tool on one XML file (or folder).
# Usage: ./bench.sh <file.xml> [more tool options, see --help]
# Builds the jar first if it does not exist yet (needs JDK 21 and Maven).

set -euo pipefail

if [ $# -lt 1 ]; then
  echo "Usage: $0 <file.xml|dir> [options]" >&2
  echo "Run '$0 --help' for all options of the benchmark tool." >&2
  exit 2
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
JAR="$SCRIPT_DIR/target/ph-xml-parser-bench.jar"

if [ ! -f "$JAR" ]; then
  echo "Building $JAR ..." >&2
  (cd "$SCRIPT_DIR" && mvn -q clean package -DskipTests)
fi

exec java -jar "$JAR" "$@"
