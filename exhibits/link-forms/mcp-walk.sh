#!/usr/bin/env bash
# An MCP client's walk through the door, by curl: JSON-RPC over streamable HTTP at /mcp. The tool list, a look
# at a failed step, restarting it, and the acts an agent may not perform. Usage: ./mcp-walk.sh 8481
set -euo pipefail
mcp="http://localhost:${1:-8481}/mcp"
headers=$(mktemp)
trap 'rm -f "$headers"' EXIT

# One JSON-RPC message; the answer comes back as one server-sent event, whose data line is the reply.
rpc() {
  curl -s -D "$headers" -X POST "$mcp" \
    -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' \
    ${session:+-H "Mcp-Session-Id: $session"} -d "$1" | sed -n '/^{/p; s/^data://p'
}

# A tool call, showing the request and the tool's answer, which is JSON in a text content.
call() {
  echo "\$ tools/call $1 $2"
  rpc "{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":{\"name\":\"$1\",\"arguments\":$2}}" |
    jq '.result | if .isError then {refused: .content[0].text} else (.content[0].text | fromjson) end'
  echo
}

echo "# Starting a session"
rpc '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"curl","version":"1"}}}' |
  jq -c '.result.serverInfo'
session=$(grep -i '^mcp-session-id:' "$headers" | cut -d' ' -f2 | tr -d '\r')
curl -s -o /dev/null -X POST "$mcp" -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' \
  -H "Mcp-Session-Id: $session" -d '{"jsonrpc":"2.0","method":"notifications/initialized"}'
echo

echo "# The tools: two, however many operations the service has"
rpc '{"jsonrpc":"2.0","id":2,"method":"tools/list"}' | jq -c '.result.tools[] | {name, annotations}'
echo

echo "# look with no resource starts at the entry point, the run"
call look '{}'

echo "# look at the failed step: it offers restart"
call look '{"resource":"/runs/1/steps/unit-tests"}'

echo "# act: restart it, as the form says. The step now offers cancel"
call act '{"resource":"/runs/1/steps/unit-tests","act":"restart","fields":{}}'

echo "# act: a blank owner is refused before anything is sent"
call act '{"resource":"/runs/1","act":"reassign","fields":{"owner":""}}'

echo "# act: discard is kept out of MCP with @NoMcp, so it is not offered here"
call act '{"resource":"/runs/1","act":"discard"}'

echo "# look at another service is refused"
call look '{"resource":"https://docs.example.com/workflows"}'
