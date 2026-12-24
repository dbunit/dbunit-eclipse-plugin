#!/usr/bin/env python3
"""
Checks the links of a generated Maven site.

Usage:
    check_site_links.py target/site

It prints each link, image, and other file of a page that the site does not have, and each link to an anchor
that its page does not have. It does not check links to other sites.
"""

import argparse
import html.parser
import pathlib
import posixpath
import sys
import urllib.parse


class Page(html.parser.HTMLParser):
    """The anchors and the links of a page."""

    def __init__(self, text):
        super().__init__()
        self.anchors = set()
        self.links = []
        self.feed(text)
        self.close()

    def handle_starttag(self, tag, attributes):
        for name, value in attributes:
            if name == "id" or (tag == "a" and name == "name"):
                self.anchors.add(value)
            elif name in ("href", "src") and value:
                self.links.append(value)


def read_pages(site, files):
    return {name: Page((site / name).read_text(encoding="utf-8")) for name in sorted(files) if name.endswith(".html")}


def is_missing(link, page_name, files, pages):
    """Returns whether the link of the page needs a file or an anchor that the site does not have."""
    url = urllib.parse.urlsplit(link)
    if url.scheme or url.netloc:
        return False
    target = page_name
    if url.path:
        path = posixpath.join(posixpath.dirname(page_name), urllib.parse.unquote(url.path))
        target = posixpath.normpath(path)
    if target not in files or url.path.endswith("/"):
        # A web server answers the address of a folder with its index page.
        target = posixpath.normpath(posixpath.join(target, "index.html"))
    if target not in files:
        return True
    anchor = urllib.parse.unquote(url.fragment)
    # A browser goes to the top of any page for "top".
    return target in pages and anchor.lower() not in ("", "top") and anchor not in pages[target].anchors


def problems(site):
    """Returns a line for each link whose target is missing."""
    # Names, not paths: Windows would ignore the case of a path, and the web server does not.
    files = {file.relative_to(site).as_posix() for file in site.rglob("*") if file.is_file()}
    pages = read_pages(site, files)
    if not pages:
        sys.exit(f"ERROR: The folder {site} has no pages.")
    return [
        f"{name}: the site does not have {link}"
        for name, page in pages.items()
        for link in page.links
        if is_missing(link, name, files, pages)
    ]


def main(arguments=None):
    parser = argparse.ArgumentParser(description="Checks the links of a generated Maven site.")
    parser.add_argument("site", type=pathlib.Path, help="the folder of the generated site")
    options = parser.parse_args(arguments)
    found = problems(options.site)
    if found:
        print("\n".join(found))
        sys.exit(f"ERROR: The site has {len(found)} link(s) without a target.")


if __name__ == "__main__":
    main()
