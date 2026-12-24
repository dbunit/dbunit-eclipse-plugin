#!/usr/bin/env python3
"""
Edits the release elements of src/changes/changes.xml.

Usage:
    changes_release.py add 1.2.0           Adds the unreleased version 1.2.0-SNAPSHOT as the first release.
    changes_release.py rename 1.2.0 1.3.0  Renames the unreleased version 1.2.0-SNAPSHOT to 1.3.0-SNAPSHOT.

The script changes only the text of the element, so the formatting and the line ends of the file stay.
"""

import argparse
import re
import sys
import xml.etree.ElementTree as ET

NAMESPACE = {"c": "http://maven.apache.org/changes/2.0.0"}
SNAPSHOT = "-SNAPSHOT"
# The rest of a start tag; a quoted value can contain ">".
ATTRIBUTES = r'(?:[^>"]|"[^"]*")*'


class ChangesError(Exception):
    """A changes.xml that does not fit the requested step."""


def releases(text):
    """Returns the release elements in the order of the file, which is newest first."""
    try:
        root = ET.fromstring(text.encode("utf-8"))
    except ET.ParseError as error:
        raise ChangesError(f"The file is not valid XML: {error}") from error
    return root.findall("c:body/c:release", NAMESPACE)


def versions(text):
    return [release.get("version") for release in releases(text)]


def verified(text, expected_versions):
    """Returns the edited text after checking that the edit reached the right element."""
    actual_versions = versions(text)
    if actual_versions != expected_versions:
        raise ChangesError(f"The edit gave the releases {actual_versions}, not {expected_versions}.")
    return text


def set_attribute(text, version, name, value):
    """Sets an attribute of the start tag of one release."""
    tag = re.search(rf'<release\b{ATTRIBUTES}\bversion="{re.escape(version)}"{ATTRIBUTES}>', text)
    if tag is None:
        raise ChangesError(f"The file has no release {version}.")
    new_tag, count = re.subn(rf'(\b{name}=)"[^"]*"', lambda match: f'{match[1]}"{value}"', tag[0], count=1)
    if count == 0:
        raise ChangesError(f"The release {version} has no attribute {name}.")
    return text[: tag.start()] + new_tag + text[tag.end():]


def add(text, version):
    """Adds the unreleased version as the first release."""
    old_versions = versions(text)
    unreleased = [old for old in old_versions if old.endswith(SNAPSHOT)]
    if unreleased:
        raise ChangesError(f"The file already has the unreleased version {unreleased[0]}.")
    if version in old_versions:
        raise ChangesError(f"The file already has the release {version}.")
    body = re.search(r"<body>[ \t]*(\r?\n)([ \t]*)(?=<release\b)", text)
    if body is None:
        raise ChangesError("The file has no release directly below <body>.")
    newline, indent = body.groups()
    element = (
        f'<release version="{version}{SNAPSHOT}" date="TBD" description="">{newline}'
        f"{indent}</release>{newline}{indent}"
    )
    return verified(text[: body.end()] + element + text[body.end():], [version + SNAPSHOT] + old_versions)


def rename(text, old_version, new_version):
    """Renames the unreleased version."""
    old_versions = versions(text)
    if new_version in old_versions:
        raise ChangesError(f"The file already has the release {new_version}.")
    old_name = old_version + SNAPSHOT
    new_name = new_version + SNAPSHOT
    new_text = set_attribute(text, old_name, "version", new_name)
    return verified(new_text, [new_name if old == old_name else old for old in old_versions])


def version_argument(value):
    if re.fullmatch(r"\d+\.\d+\.\d+", value) is None:
        raise argparse.ArgumentTypeError(f"'{value}' is not an X.Y.Z version")
    return value


def parse_arguments(arguments):
    parser = argparse.ArgumentParser(description="Edits the release elements of changes.xml.")
    parser.add_argument("--file", default="src/changes/changes.xml", help="the changes.xml file")
    commands = parser.add_subparsers(dest="command", required=True)

    add_command = commands.add_parser("add", help="add an unreleased version")
    add_command.add_argument("version", type=version_argument)

    rename_command = commands.add_parser("rename", help="rename the unreleased version")
    rename_command.add_argument("version", type=version_argument)
    rename_command.add_argument("new_version", type=version_argument)
    return parser.parse_args(arguments)


def main(arguments=None):
    options = parse_arguments(arguments)
    # newline="" keeps the line ends of the file.
    with open(options.file, encoding="utf-8", newline="") as file:
        text = file.read()
    try:
        if options.command == "add":
            new_text = add(text, options.version)
        else:
            new_text = rename(text, options.version, options.new_version)
    except ChangesError as error:
        sys.exit(f"ERROR: {options.file}: {error}")
    with open(options.file, "w", encoding="utf-8", newline="") as file:
        file.write(new_text)


if __name__ == "__main__":
    main()
