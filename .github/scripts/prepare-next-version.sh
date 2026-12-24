#!/usr/bin/env bash
#
# Sets the next development version in the working copy: in the poms, the MANIFEST.MF files, feature.xml,
# and src/changes/changes.xml. It commits nothing.
#
# After a release, the next version is the lowest open milestone X.Y.Z above the released version, or
# without such a milestone the next patch version. When the current version is not released yet, the
# script changes it only when it gets the new version as its argument.
#
# Usage: prepare-next-version.sh [<X.Y.Z>]
# Environment: REPOSITORY=<owner>/<repo>; GH_TOKEN for the gh CLI; PYTHON, by default python3.
# Output: "next=<X.Y.Z>" in the file $GITHUB_OUTPUT, if set, when the script changed the version.
# Requires: gh, git, sort with -V.

set -euo pipefail

requested="${1:-}"
repository="${REPOSITORY:?REPOSITORY must be set to <owner>/<repo>}"
python="${PYTHON:-python3}"
scripts_dir="$(cd "$(dirname "$0")" && pwd)"
version_pattern='^[0-9]+\.[0-9]+\.[0-9]+$'

fail() {
  echo "::error::$1"
  exit 1
}

cd "${scripts_dir}/../.."

pom_version="$(./mvnw -B -N -q help:evaluate -Dexpression=project.version -DforceStdout)"
current="${pom_version%-SNAPSHOT}"
if [ "${current}" = "${pom_version}" ] || ! [[ "${current}" =~ ${version_pattern} ]]; then
  fail "The version of the root pom.xml, '${pom_version}', is not an X.Y.Z-SNAPSHOT version."
fi

# gh runs in plain assignments, where set -e stops the script when it fails.
release_tags="$(gh release list --repo "${repository}" --limit 1000 --exclude-drafts \
    --json tagName --jq '.[].tagName')"
if grep -qxF "eclipse-plugin-${current}" <<< "${release_tags}"; then
  released=true
else
  released=false
fi

if [ -n "${requested}" ]; then
  next="${requested}"
  [[ "${next}" =~ ${version_pattern} ]] || fail "'${next}' is not an X.Y.Z version."
elif [ "${released}" = false ]; then
  echo "::notice::main is at ${pom_version}, which is not released yet, so there is nothing to do."
  exit 0
else
  milestones="$(gh api --paginate "repos/${repository}/milestones?state=open" --jq '.[].title')"
  next="$( { grep -E "${version_pattern}" <<< "${milestones}" || true; echo "${current}"; } \
      | sort -uV | awk -v current="${current}" 'above { print; exit } $0 == current { above = 1 }')"
  if [ -z "${next}" ]; then
    next="${current%.*}.$((${current##*.} + 1))"
    echo "::notice::No open milestone is above ${current}, so ${next} is the next patch version."
  fi
fi
if [ "${next}" = "${current}" ] || [ "$(printf '%s\n' "${current}" "${next}" | sort -V | tail -n 1)" != "${next}" ]; then
  fail "The next version ${next} is not above the current version ${current}."
fi

echo "Changing the version from ${current} to ${next}"
./mvnw -e -B org.eclipse.tycho:tycho-versions-plugin:set-version -DnewVersion="${next}-SNAPSHOT"
if [ "${released}" = true ]; then
  "${python}" "${scripts_dir}/changes_release.py" add "${next}"
else
  "${python}" "${scripts_dir}/changes_release.py" rename "${current}" "${next}"
fi

if git grep -n -F -e "${current}-SNAPSHOT" -e "${current}.qualifier" \
    -- '*pom.xml' '*MANIFEST.MF' '*feature.xml' src/changes/changes.xml; then
  fail "These files still have the version ${current}."
fi
if [ -n "${GITHUB_OUTPUT:-}" ]; then
  echo "next=${next}" >> "${GITHUB_OUTPUT}"
fi
