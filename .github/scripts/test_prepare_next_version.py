"""Tests of prepare-next-version.sh, in the sandbox of conftest.py, whose version is 1.2.0-SNAPSHOT."""

import pytest

SCRIPT = ".github/scripts/prepare-next-version.sh"


@pytest.fixture
def released(sandbox):
    """The sandbox after the release of 1.2.0."""
    changes = sandbox.read("src/changes/changes.xml")
    sandbox.write("src/changes/changes.xml", changes.replace('"1.2.0-SNAPSHOT" date="TBD"', '"1.2.0" date="Jan 5, 2027"'))
    sandbox.commit("release: Prep 1.2.0")
    sandbox.answer("releases", [{"tagName": "eclipse-plugin-1.2.0"}, {"tagName": "eclipse-plugin-1.1.0"}])
    sandbox.answer("milestones", [])
    return sandbox


@pytest.fixture
def unreleased(sandbox):
    sandbox.answer("releases", [{"tagName": "eclipse-plugin-1.1.0"}])
    return sandbox


def assert_version(sandbox, version, changes_versions):
    """Asserts the version of every file, and the version that the workflow gets."""
    actual = (
        sandbox.read("pom.xml").count(f"<version>{version}-SNAPSHOT</version>"),
        sandbox.read("META-INF/MANIFEST.MF"),
        [line.split('"')[1] for line in sandbox.read("src/changes/changes.xml").splitlines() if "<release " in line],
        sandbox.output.read_text(encoding="utf-8"),
    )
    assert actual == (1, f"Bundle-Version: {version}.qualifier\n", changes_versions, f"next={version}\n")


@pytest.mark.parametrize(
    ("milestones", "version"),
    [
        (["2.0.0", "1.10.0", "1.9.0", "1.2.0"], "1.9.0"),
        (["1.10.0"], "1.10.0"),
        (["1.2.0"], "1.2.1"),
        (["1.3", "v1.4.0", "Backlog"], "1.2.1"),
    ],
)
def test_prepare_when_the_version_is_released_takes_the_lowest_milestone_above_or_the_next_patch(
    released, milestones, version
):
    released.answer("milestones", [{"title": title} for title in milestones])
    code, output = released.run(SCRIPT)
    assert code == 0, output
    assert_version(released, version, [f"{version}-SNAPSHOT", "1.2.0", "1.1.0"])


def test_prepare_when_the_version_is_released_takes_the_requested_version(released):
    released.answer("milestones", [{"title": "1.3.0"}])
    code, output = released.run(SCRIPT, "2.0.0")
    assert code == 0, output
    assert_version(released, "2.0.0", ["2.0.0-SNAPSHOT", "1.2.0", "1.1.0"])


def test_prepare_when_the_version_is_not_released_changes_nothing(unreleased):
    code, output = unreleased.run(SCRIPT)
    assert (code, unreleased.git("status", "--short"), unreleased.output.read_text(encoding="utf-8")) == (0, "", "")
    assert "main is at 1.2.0-SNAPSHOT, which is not released yet" in output


def test_prepare_when_the_version_is_not_released_renames_it_to_the_requested_version(unreleased):
    code, output = unreleased.run(SCRIPT, "1.3.0")
    assert code == 0, output
    assert_version(unreleased, "1.3.0", ["1.3.0-SNAPSHOT", "1.1.0"])


@pytest.mark.parametrize(
    ("requested", "error"),
    [
        ("1.1.1", "The next version 1.1.1 is not above the current version 1.2.0."),
        ("1.2.0", "The next version 1.2.0 is not above the current version 1.2.0."),
        ("1.3.0-SNAPSHOT", "'1.3.0-SNAPSHOT' is not an X.Y.Z version."),
    ],
)
def test_prepare_when_the_requested_version_does_not_fit_fails_and_changes_nothing(unreleased, requested, error):
    code, output = unreleased.run(SCRIPT, requested)
    assert (code, unreleased.git("status", "--short")) == (1, "")
    assert f"::error::{error}" in output


def test_prepare_when_the_pom_has_no_snapshot_version_fails(unreleased):
    unreleased.write("pom.xml", unreleased.read("pom.xml").replace("-SNAPSHOT", ""))
    code, output = unreleased.run(SCRIPT, "1.3.0")
    assert code == 1
    assert "::error::The version of the root pom.xml, '1.2.0', is not an X.Y.Z-SNAPSHOT version." in output


def test_prepare_when_a_file_keeps_the_old_version_fails(released):
    (released.answers / "keep-manifest").touch()
    code, output = released.run(SCRIPT)
    assert (code, released.output.read_text(encoding="utf-8")) == (1, "")
    assert "META-INF/MANIFEST.MF:1:Bundle-Version: 1.2.0.qualifier" in output
    assert "::error::These files still have the version 1.2.0." in output


def test_prepare_when_gh_fails_stops_and_changes_nothing(sandbox):
    code, output = sandbox.run(SCRIPT, "1.3.0")
    assert (code, sandbox.git("status", "--short")) == (4, "")
    assert "gh auth login" in output
