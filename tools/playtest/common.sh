# Shared settings, sourced by the playtest scripts.
set -euo pipefail
ROOT=$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)
RUN=$ROOT/run-test
STATE=$RUN/.playtest
NAME=ClaudeTester
INSTANCE=stonks-test
PORT=25567
RCON_PORT=25577
# :99 is ArdanBorn's playtest display, so both can run at once.
export DISPLAY=:98
# Seconds the client waits for the server's resource pack after joining: this server sends none.
PACK_WAIT=0
mkdir -p "$STATE"
