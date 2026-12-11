# Shared settings, sourced by the playtest scripts.
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
RUN=$ROOT/run-test
STATE=$RUN/.playtest
PORT=25567
RCON_PORT=25577
mkdir -p "$STATE"
