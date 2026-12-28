#!/usr/bin/env bash
# One-time Google Cloud setup for running the device tests on Firebase Test Lab (docs/testing.md),
# run by the owner in Cloud Shell:
#
#   bash <(curl -fsSL https://raw.githubusercontent.com/jeffrwatts/AstroPlanner/main/ops/setup-test-lab.sh) <test-project-id>
#
# The project is a dedicated Firebase project for testing only, created first in the Firebase
# console (Spark plan, no Analytics). Firebase's docs warn that the roles needed to run tests reach
# every Cloud Storage bucket in a project, so the tests run away from the backend's project and
# its data. On the Spark plan the project has no billing account, so it cannot run up charges.
#
# What it does:
#   - enables the APIs Test Lab and keyless sign-in need;
#   - creates the service account the Device tests workflow acts as, with the Editor role on this
#     project only (what Test Lab's own results bucket requires; the project holds nothing else);
#   - creates a workload identity pool whose provider accepts only this repository's workflows
#     on main, and lets them act as that service account. No key is created.
#
# Safe to run again: anything that already exists is left as it is.
set -euo pipefail

PROJECT="${1:?usage: setup-test-lab.sh <test-project-id>}"
REPO="jeffrwatts/AstroPlanner"
POOL="github"
PROVIDER="astroplanner"
SA_NAME="test-lab-runner"
SA="$SA_NAME@$PROJECT.iam.gserviceaccount.com"

gcloud config set project "$PROJECT" --quiet >/dev/null
NUMBER="$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')"
echo "Project $PROJECT ($NUMBER)"

echo "Enabling APIs…"
gcloud services enable testing.googleapis.com toolresults.googleapis.com \
  iam.googleapis.com iamcredentials.googleapis.com sts.googleapis.com --quiet

if gcloud iam service-accounts describe "$SA" >/dev/null 2>&1; then
  echo "Service account $SA exists"
else
  gcloud iam service-accounts create "$SA_NAME" \
    --display-name="Device tests on Firebase Test Lab (GitHub Actions)" --quiet
  echo "Created $SA"
fi
# A new service account takes a few seconds to be usable in IAM policies; retry until it is.
for attempt in 1 2 3 4 5 6; do
  if gcloud projects add-iam-policy-binding "$PROJECT" \
       --member="serviceAccount:$SA" --role=roles/editor --condition=None --quiet >/dev/null 2>&1; then
    echo "Granted Editor on $PROJECT only"
    break
  fi
  [ "$attempt" = 6 ] && { echo "Could not grant Editor to $SA; run this script again in a minute." >&2; exit 1; }
  sleep 10
done

if gcloud iam workload-identity-pools describe "$POOL" --location=global >/dev/null 2>&1; then
  echo "Workload identity pool $POOL exists"
else
  gcloud iam workload-identity-pools create "$POOL" --location=global \
    --display-name="GitHub Actions" --quiet
  echo "Created pool $POOL"
fi

# Tokens from any other repository, or from a branch other than main, are refused here.
CONDITION="assertion.repository == '$REPO' && assertion.ref == 'refs/heads/main'"
if gcloud iam workload-identity-pools providers describe "$PROVIDER" \
     --workload-identity-pool="$POOL" --location=global >/dev/null 2>&1; then
  echo "Provider $PROVIDER exists"
else
  gcloud iam workload-identity-pools providers create-oidc "$PROVIDER" \
    --workload-identity-pool="$POOL" --location=global \
    --issuer-uri="https://token.actions.githubusercontent.com" \
    --attribute-mapping="google.subject=assertion.sub,attribute.repository=assertion.repository,attribute.ref=assertion.ref" \
    --attribute-condition="$CONDITION" --quiet
  echo "Created provider $PROVIDER: $CONDITION"
fi

POOL_NAME="projects/$NUMBER/locations/global/workloadIdentityPools/$POOL"
gcloud iam service-accounts add-iam-policy-binding "$SA" \
  --member="principalSet://iam.googleapis.com/$POOL_NAME/attribute.repository/$REPO" \
  --role=roles/iam.workloadIdentityUser --quiet >/dev/null
echo "$SA usable by $REPO workflows on main only"

cat <<DONE

Done. Add these as repository variables (Settings → Secrets and variables → Actions →
Variables). None of them is a secret:

  TEST_LAB_PROJECT                     $PROJECT
  TEST_LAB_WORKLOAD_IDENTITY_PROVIDER  $POOL_NAME/providers/$PROVIDER
  TEST_LAB_SERVICE_ACCOUNT             $SA

Then run the Device tests workflow from the Actions tab (Run workflow, on main).
DONE
