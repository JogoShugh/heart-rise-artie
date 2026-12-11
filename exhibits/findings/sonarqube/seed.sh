#!/bin/sh
# Seeds the findings exhibit's SonarQube (run.sh): gives admin a new random password and makes it an API token,
# both kept in sonarqube/sonar.env and never printed, then scans sample/ as project orders so it holds findings.
# The scanner is SonarScanner CLI on this Mac (SONAR_SCANNER; the Docker scanner image is amd64 only).
#   sonarqube/seed.sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
S=http://localhost:9000
env_file="$here/sonar.env"
scanner=${SONAR_SCANNER:-$HOME/.artie/sonar/cli/sonar-scanner-8.3.1.16491/bin/sonar-scanner}
export JAVA_HOME=${JAVA_HOME:-$HOME/.sdkman/candidates/java/21.0.12-graal}
# shellcheck disable=SC1090
[ ! -f "$env_file" ] || . "$env_file"

if [ -z "${SONAR_TOKEN:-}" ]; then
  echo "SonarQube: a new admin password and an API token (once)…" >&2
  password="$(openssl rand -hex 12)Aa1!"
  curl -sf -u admin:admin -X POST "$S/api/users/change_password" \
    --data-urlencode login=admin --data-urlencode previousPassword=admin \
    --data-urlencode "password=$password" >/dev/null
  SONAR_TOKEN=$(curl -sf -u "admin:$password" -X POST "$S/api/user_tokens/generate" \
    --data-urlencode name=findings-gateway | sed -E 's/.*"token":"([^"]+)".*/\1/')
  umask 077
  printf 'SONAR_ADMIN_PASSWORD=%s\nSONAR_TOKEN=%s\n' "$password" "$SONAR_TOKEN" > "$env_file"
fi

echo "SonarQube: scanning sample/ as project orders…" >&2
export SONAR_TOKEN
(cd "$here/sample" && "$scanner" -Dsonar.host.url="$S" -Dsonar.scanner.skipJreProvisioning=true \
  -Dsonar.projectKey=orders -Dsonar.projectName=orders -Dsonar.sources=. -Dsonar.python.version=3.12 \
  -Dsonar.working.directory="$here/.scannerwork" >/dev/null)
echo "SonarQube: waiting for the analysis…" >&2
until curl -sf -H "Authorization: Bearer $SONAR_TOKEN" "$S/api/ce/component?component=orders" \
  | grep '"queue":\[\]' | grep -q '"status":"SUCCESS"'; do sleep 3; done
count=$(curl -sf -H "Authorization: Bearer $SONAR_TOKEN" "$S/api/issues/search?components=orders&ps=1" \
  | sed -E 's/^\{"total":([0-9]+).*/\1/')
echo "SonarQube: project orders holds $count findings" >&2
