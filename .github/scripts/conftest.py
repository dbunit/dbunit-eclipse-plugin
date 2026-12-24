"""The sandbox in which the tests run the release scripts: a small Git repository with stubs of mvnw and gh."""

import json
import os
import pathlib
import shutil
import subprocess
import sys

import pytest

ROOT = pathlib.Path(__file__).resolve().parents[2]
POM = """<project>
  <version>1.2.0-SNAPSHOT</version>
  <properties>
    <project.build.outputTimestamp>2026-12-24T14:00:00Z</project.build.outputTimestamp>
  </properties>
</project>
"""
MANIFEST = "Bundle-Version: 1.2.0.qualifier\n"
CHANGES = """<document xmlns="http://maven.apache.org/changes/2.0.0">
  <body>
    <release version="1.2.0-SNAPSHOT" date="TBD" description="Move rows.">
      <action dev="jeffjensen" type="add" issue="19" system="github">Move rows.</action>
    </release>
    <release version="1.1.0" date="Dec 24, 2026" description="Move columns.">
      <action dev="jeffjensen" type="add" issue="18" system="github">Move columns.</action>
    </release>
  </body>
</document>
"""
# Answers with the JSON file of the test, through the real jq with the filter of the caller. Without the file, it
# fails as gh does without a login.
GH = r"""#!/usr/bin/env bash
set -euo pipefail
case "$1 $2" in
  "release list") answer="${ANSWERS}/releases.json" ;;
  "api --paginate") answer="${ANSWERS}/milestones.json" ;;
  "run list") answer="${ANSWERS}/runs.json" ;;
  *) echo "The stub of gh does not know: $*" >&2; exit 2 ;;
esac
[ -f "${answer}" ] || { echo "To get started with GitHub CLI, please run: gh auth login" >&2; exit 4; }
while [ "$1" != --jq ]; do shift; done
jq -r "$2" "${answer}" | tr -d '\r'
"""
MVNW = r"""#!/usr/bin/env bash
set -euo pipefail
version="$(sed -n 's|^  <version>\(.*\)</version>$|\1|p' pom.xml)"
arguments="$*"
case "${arguments}" in
  *-Dexpression=project.version*) printf %s "${version}" ;;
  *-Dexpression=project.build.outputTimestamp*)
    sed -n 's|^    <project.build.outputTimestamp>\(.*\)</project.build.outputTimestamp>$|\1|p' pom.xml
    ;;
  *:set-version*)
    new="${arguments##*-DnewVersion=}"
    sed -i "s|${version}|${new}|" pom.xml
    [ -f "${ANSWERS}/keep-manifest" ] || sed -i "s|${version%-SNAPSHOT}|${new%-SNAPSHOT}|" META-INF/MANIFEST.MF
    ;;
  "clean verify")
    echo built >> "${ANSWERS}/builds"
    if [ -f "${ANSWERS}/build.sh" ]; then . "${ANSWERS}/build.sh"; fi
    ;;
  *) echo "The stub of mvnw does not know: ${arguments}" >&2; exit 2 ;;
esac
"""


class Sandbox:
    """A repository on the branch main with the version 1.2.0-SNAPSHOT."""

    def __init__(self, directory):
        self.root = directory / "repository"
        self.answers = directory / "answers"
        self.output = directory / "output"
        self.answers.mkdir()
        self.output.touch()
        (directory / "gitconfig").touch()
        self.write("pom.xml", POM)
        self.write("META-INF/MANIFEST.MF", MANIFEST)
        self.write("src/changes/changes.xml", CHANGES)
        self.script("mvnw", MVNW)
        for source in (ROOT / ".github" / "scripts").glob("*"):
            if source.suffix in (".py", ".sh"):
                self.copy(source.relative_to(ROOT))
        commands = directory / "commands"
        commands.mkdir()
        gh = commands / "gh"
        gh.write_text(GH, encoding="utf-8", newline="\n")
        gh.chmod(0o755)
        self.environment = os.environ | {
            "PATH": str(commands) + os.pathsep + os.environ["PATH"],
            "ANSWERS": self.answers.as_posix(),
            "REPOSITORY": "dbunit/sandbox",
            "PYTHON": sys.executable,
            "GITHUB_OUTPUT": self.output.as_posix(),
            "GIT_CONFIG_GLOBAL": (directory / "gitconfig").as_posix(),
            "GIT_CONFIG_NOSYSTEM": "1",
        }
        self.git("init", "--quiet", "--initial-branch=main")
        self.git("config", "user.name", "Test")
        self.git("config", "user.email", "test@example.invalid")
        self.commit("Start")

    def write(self, path, text):
        file = self.root / path
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(text, encoding="utf-8", newline="\n")

    def read(self, path):
        return (self.root / path).read_text(encoding="utf-8")

    def script(self, path, text):
        self.write(path, text)
        (self.root / path).chmod(0o755)

    def copy(self, path):
        (self.root / path).parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(ROOT / path, self.root / path)

    def answer(self, name, value):
        """Sets what gh answers."""
        (self.answers / f"{name}.json").write_text(json.dumps(value), encoding="utf-8")

    def git(self, *arguments):
        run = subprocess.run(
            ["git", *arguments], cwd=self.root, env=self.environment, capture_output=True, encoding="utf-8", check=True
        )
        return run.stdout.strip()

    def commit(self, subject):
        self.git("add", "--all")
        self.git("commit", "--quiet", "--message", subject)
        return self.git("rev-parse", "HEAD")

    def run(self, script, *arguments):
        """Runs a script and returns its exit code and everything that it printed."""
        # Without the full path, Windows starts the bash of WSL.
        run = subprocess.run(
            [shutil.which("bash"), script, *arguments],
            cwd=self.root,
            env=self.environment,
            stdout=subprocess.PIPE,
            stderr=subprocess.STDOUT,
            encoding="utf-8",
        )
        return run.returncode, run.stdout


@pytest.fixture
def sandbox(tmp_path):
    return Sandbox(tmp_path)
