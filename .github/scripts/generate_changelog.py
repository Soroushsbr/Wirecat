#!/usr/bin/env python3
"""Generate a detailed Wirecat release changelog from real Git history.

Inputs are read from environment variables and optional temp files so that
untrusted text (for example, custom release notes) never needs to be embedded
in shell command lines. The script has no third-party dependencies.
"""

from __future__ import annotations

import argparse
import html
import os
import re
import subprocess
import sys
from pathlib import Path
from urllib.parse import quote


CATEGORY_ORDER = [
    "Features",
    "UI & Visual Improvements",
    "Localization & Languages",
    "Bug Fixes & Stability",
    "Performance & Refactoring",
    "Build/CI & Maintenance",
    "Other Changes",
]

LANGUAGE_NAMES = {
    "values": "English (default)",
    "values-fa": "Persian (فارسی)",
    "values-in": "Indonesian (Bahasa Indonesia)",
    "values-es": "Spanish (Español)",
    "values-zh-rCN": "Chinese (Simplified) (简体中文)",
    "values-ar": "Arabic (العربية)",
    "values-pt-rBR": "Portuguese (Brazil) (Português (Brasil))",
    "values-ru": "Russian (Русский)",
    "values-fr": "French (Français)",
    "values-de": "German (Deutsch)",
    "values-hi": "Hindi (हिन्दी)",
    "values-ja": "Japanese (日本語)",
}

LOCALIZATION_TYPES = {
    "i18n",
    "l10n",
    "locale",
    "locales",
    "localization",
    "localisation",
    "translation",
    "translations",
    "lang",
    "languages",
}
LOCALIZATION_SCOPES = {
    "i18n",
    "l10n",
    "locale",
    "locales",
    "localization",
    "localisation",
    "translation",
    "translations",
    "lang",
    "language",
    "languages",
    "strings",
}
UI_TYPES = {"ui", "ux", "style", "design", "visual", "theme"}
UI_SCOPES = {"ui", "ux", "style", "design", "visual", "theme", "chart", "layout", "animation", "color", "colors"}
FEATURE_TYPES = {"feat", "feature", "add"}
FIX_TYPES = {"fix", "bugfix", "hotfix", "fixes"}
PERF_TYPES = {"perf", "performance", "refactor", "refactoring"}
MAINT_TYPES = {"build", "ci", "chore", "docs", "doc", "test", "tests", "deps", "release", "workflow", "gradle"}

CONVENTIONAL_RE = re.compile(
    r"^(?P<type>[A-Za-z][A-Za-z0-9_-]*)(?:\((?P<scope>[^)]*)\))?(?P<breaking>!)?:\s*(?P<desc>.+)$"
)
MERGE_RE = re.compile(r"^merge\s+(?:pull request|branch|remote-tracking branch)\b", re.IGNORECASE)
LOCALIZATION_WORD_RE = re.compile(
    r"\b(?:i18n|l10n|locale\w*|locali[sz]ation|translation\w*|lang(?:uage)?s?|"
    r"persian|farsi|indonesian|spanish|chinese|arabic|portuguese|russian|french|"
    r"german|hindi|japanese|english)\b",
    re.IGNORECASE,
)
UI_WORD_RE = re.compile(
    r"\b(?:ui|ux|design|visual|chart|theme|color|colors|layout|animation|smooth|"
    r"icon|badge|card|gradient|style|styling|dark|light)\b",
    re.IGNORECASE,
)
FIX_WORD_RE = re.compile(
    r"\b(?:fix(?:ed|es|ing)?|bug(?:s|fix)?|crash(?:ed|es)?|stability|"
    r"resolv(?:e|ed|es|ing)|correct(?:ed|s|ing)?|prevent(?:ed|s|ing)?|"
    r"error(?:s)?|leak(?:s|ed)?|issue(?:s)?)\b",
    re.IGNORECASE,
)
PERF_WORD_RE = re.compile(
    r"\b(?:perf|performance|optimi[sz](?:e|ed|es|ing)|refactor\w*|cleanup|"
    r"simplif(?:y|ies|ied|ication)|memory|faster)\b",
    re.IGNORECASE,
)
BUILD_WORD_RE = re.compile(
    r"\b(?:ci|build|workflow|gradle|dependenc(?:y|ies)|dependencies|release|"
    r"tests?|docs?|readme|chore|signing|keystore|github|actions?|apk)\b",
    re.IGNORECASE,
)
FEATURE_WORD_RE = re.compile(
    r"\b(?:add|adds|added|adding|implement|implements|implemented|introduce|"
    r"introduces|introduced|support|supports|supported|new|create|creates|"
    r"created|feature|features)\b",
    re.IGNORECASE,
)
LANGUAGE_PATH_RE = re.compile(r"^app/src/main/res/(values(?:-[^/]+)?)/strings\.xml$")


def run_git(args: list[str], repo_root: Path) -> subprocess.CompletedProcess[str]:
    env = os.environ.copy()
    env.setdefault("GIT_PAGER", "cat")
    env.setdefault("GIT_OPTIONAL_LOCKS", "0")
    return subprocess.run(
        ["git", "-c", "color.ui=false", "-c", "core.quotePath=false"] + args,
        cwd=str(repo_root),
        env=env,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )


def git_text(args: list[str], repo_root: Path) -> str:
    proc = run_git(args, repo_root)
    if proc.returncode != 0:
        return ""
    return proc.stdout.strip()


def resolve_commit(ref: str, repo_root: Path) -> str | None:
    if not ref:
        return None
    proc = run_git(["rev-parse", "--verify", f"{ref}^{{commit}}"], repo_root)
    if proc.returncode != 0:
        return None
    value = proc.stdout.strip()
    return value or None


def escape_md(value: str) -> str:
    """Escape HTML-sensitive characters while preserving Unicode text."""
    return html.escape(value or "", quote=False)


def escape_table(value: str) -> str:
    return escape_md(value).replace("|", "\\|").replace("\r\n", "<br>").replace("\n", "<br>")


def code_span(value: str) -> str:
    text = str(value)
    fence = "`"
    while fence in text:
        fence += "`"
    pad = " " if text.startswith("`") or text.endswith("`") else ""
    return f"{fence}{pad}{text}{pad}{fence}"


def human_size(size_bytes: int) -> str:
    value = float(max(int(size_bytes), 0))
    units = ["B", "KB", "MB", "GB", "TB"]
    for index, unit in enumerate(units):
        if value < 1024.0 or index == len(units) - 1:
            if unit == "B":
                return f"{int(value)} B"
            return f"{value:.1f} {unit}"
        value /= 1024.0
    return f"{int(size_bytes)} B"


def format_asset_size(size_bytes: int) -> str:
    return f"{human_size(size_bytes)} ({int(size_bytes):,} bytes)"


def get_repo_slug(repo_root: Path) -> str:
    env_repo = os.environ.get("GITHUB_REPOSITORY", "").strip()
    if env_repo:
        return env_repo
    remote = git_text(["remote", "get-url", "origin"], repo_root)
    if not remote:
        return ""
    match = re.search(r"github\.com[:/](?P<slug>[^/]+/[^/]+?)(?:\.git)?$", remote)
    return match.group("slug") if match else ""


def detect_base_ref(repo_root: Path, version_tag: str, requested_base: str) -> tuple[str, str | None, bool]:
    """Return (display_ref, resolved_commit, is_single_root_commit)."""
    head_commit = resolve_commit("HEAD", repo_root)
    if not head_commit:
        return "", None, False

    if requested_base:
        resolved = resolve_commit(requested_base, repo_root)
        if resolved:
            return requested_base, resolved, False
        print(
            f"Warning: BASE_REF '{requested_base}' could not be resolved; auto-detecting instead.",
            file=sys.stderr,
        )

    tags = git_text(["tag", "--sort=-v:refname"], repo_root).splitlines()
    for tag in tags:
        candidate = tag.strip()
        if not candidate or candidate == version_tag:
            continue
        resolved = resolve_commit(candidate, repo_root)
        if resolved:
            return candidate, resolved, False

    roots = git_text(["rev-list", "--max-parents=0", "HEAD"], repo_root).splitlines()
    root_commit = next((line.strip() for line in reversed(roots) if line.strip()), "")
    if root_commit:
        total_commits = git_text(["rev-list", "--count", "HEAD"], repo_root)
        single_root = root_commit == head_commit and total_commits == "1"
        display = "initial commit (root)" if single_root else root_commit
        return display, root_commit, single_root

    return "", None, False


def get_commits(repo_root: Path, base_commit: str | None, single_root: bool) -> list[dict[str, str]]:
    log_format = "%H%x1f%h%x1f%an%x1f%aI%x1f%s"
    if single_root:
        proc = run_git(["log", "-1", f"--format={log_format}", "HEAD"], repo_root)
    elif base_commit:
        proc = run_git(["log", f"--format={log_format}", f"{base_commit}..HEAD"], repo_root)
    else:
        proc = run_git(["log", f"--format={log_format}", "HEAD"], repo_root)

    commits: list[dict[str, str]] = []
    if proc.returncode != 0:
        return commits
    for line in proc.stdout.splitlines():
        if not line.strip():
            continue
        parts = line.split("\x1f", 4)
        if len(parts) < 5:
            continue
        full_hash, short_hash, author, author_iso, subject = parts
        commits.append(
            {
                "hash": full_hash,
                "short": short_hash or full_hash[:7],
                "author": author,
                "date": author_iso[:10],
                "subject": subject,
            }
        )
    return commits


def get_diff_info(repo_root: Path, base_commit: str | None, single_root: bool) -> tuple[str, list[dict[str, str]]]:
    if single_root:
        shortstat = git_text(
            ["diff-tree", "--no-commit-id", "--shortstat", "-r", "--root", "HEAD"], repo_root
        )
        name_status = git_text(
            ["diff-tree", "--no-commit-id", "--name-status", "-r", "--root", "HEAD"], repo_root
        )
    elif base_commit:
        shortstat = git_text(["diff", "--shortstat", f"{base_commit}..HEAD"], repo_root)
        name_status = git_text(
            ["diff", "--name-status", "-M", f"{base_commit}..HEAD"], repo_root
        )
    else:
        shortstat = ""
        name_status = ""

    changes: list[dict[str, str]] = []
    for line in name_status.splitlines():
        if not line.strip():
            continue
        parts = line.split("\t")
        status = parts[0].strip()
        if status.startswith(("R", "C")) and len(parts) >= 3:
            changes.append({"status": status[0], "path": parts[2], "old_path": parts[1]})
        elif len(parts) >= 2:
            changes.append({"status": status[0], "path": parts[1], "old_path": ""})
    return shortstat.strip(), changes


def categorize_by_keywords(text: str) -> str:
    lower = text.lower()
    if LOCALIZATION_WORD_RE.search(lower) or "values-" in lower or "strings.xml" in lower:
        return "Localization & Languages"
    if UI_WORD_RE.search(lower):
        return "UI & Visual Improvements"
    if FIX_WORD_RE.search(lower):
        return "Bug Fixes & Stability"
    if PERF_WORD_RE.search(lower):
        return "Performance & Refactoring"
    if BUILD_WORD_RE.search(lower):
        return "Build/CI & Maintenance"
    if FEATURE_WORD_RE.search(lower):
        return "Features"
    return "Other Changes"


def categorize_commit(subject: str) -> str:
    text = (subject or "").strip()
    lower = text.lower()
    if MERGE_RE.match(lower):
        return "Other Changes"
    match = CONVENTIONAL_RE.match(text)
    if not match:
        return categorize_by_keywords(lower)

    ctype = (match.group("type") or "").lower()
    scope = (match.group("scope") or "").lower()
    desc = (match.group("desc") or "").lower()
    if ctype in LOCALIZATION_TYPES or scope in LOCALIZATION_SCOPES:
        return "Localization & Languages"
    if ctype in UI_TYPES or (ctype in FEATURE_TYPES and scope in UI_SCOPES):
        return "UI & Visual Improvements"
    if ctype in FEATURE_TYPES:
        return "Features"
    if ctype in FIX_TYPES:
        return "Bug Fixes & Stability"
    if ctype in PERF_TYPES:
        return "Performance & Refactoring"
    if ctype in MAINT_TYPES:
        return "Build/CI & Maintenance"
    return categorize_by_keywords(f"{scope} {desc} {lower}")


def language_name(resource_dir: str) -> str:
    if resource_dir in LANGUAGE_NAMES:
        return LANGUAGE_NAMES[resource_dir]
    suffix = resource_dir[len("values-") :] if resource_dir.startswith("values-") else resource_dir
    return f"{resource_dir} ({suffix})"


def detect_language_changes(changes: list[dict[str, str]]) -> tuple[list[str], list[str]]:
    added: dict[str, str] = {}
    updated: dict[str, str] = {}
    for change in changes:
        status = change["status"]
        match = LANGUAGE_PATH_RE.match(change["path"])
        if not match or status == "D":
            continue
        resource_dir = match.group(1)
        name = language_name(resource_dir)
        if status == "A":
            added[resource_dir] = name
        else:
            updated[resource_dir] = name

    def fmt(items: dict[str, str]) -> list[str]:
        return [
            f"{name} ({code_span(resource_dir)})"
            for resource_dir, name in sorted(items.items(), key=lambda item: item[1].lower())
        ]

    return fmt(added), fmt(updated)


def area_for_path(path: str) -> str:
    normalized = path.replace("\\", "/")
    if normalized.startswith(".github/workflows/"):
        return "CI workflows"
    if normalized.startswith(".github/scripts/"):
        return "CI scripts"
    if normalized.startswith(".github/"):
        return "GitHub automation"
    if normalized.startswith("app/src/main/java/"):
        return "Kotlin source"
    if normalized.startswith("app/src/main/res/layout/"):
        return "UI layouts"
    if normalized.startswith("app/src/main/res/values"):
        return "String & value resources"
    if normalized.startswith("app/src/main/res/drawable"):
        return "Drawables"
    if normalized.startswith("app/src/main/res/"):
        return "Android resources"
    if normalized == "app/src/main/AndroidManifest.xml":
        return "Android manifest"
    if (
        normalized.startswith("app/build.gradle")
        or normalized.startswith("build.gradle")
        or normalized.startswith("settings.gradle")
        or normalized.startswith("gradle/")
        or normalized == "gradle.properties"
        or normalized == "gradle/wrapper/gradle-wrapper.properties"
    ):
        return "Build & Gradle"
    if normalized.lower().endswith((".md", ".rst", ".txt")) or normalized.upper().startswith("LICENSE"):
        return "Documentation"
    if normalized.startswith("app/"):
        return "Other Android app files"
    return "Repository root & other files"


def build_area_highlights(changes: list[dict[str, str]], max_areas: int = 8, max_files: int = 5) -> list[str]:
    grouped: dict[str, list[tuple[str, str]]] = {}
    for change in changes:
        area = area_for_path(change["path"])
        grouped.setdefault(area, []).append((change["status"], change["path"]))

    ordered = sorted(grouped.items(), key=lambda item: (-len(item[1]), item[0].lower()))
    lines: list[str] = []
    for area, items in ordered[:max_areas]:
        unique_items = sorted({(status, path) for status, path in items}, key=lambda pair: pair[1].lower())
        shown = [f"{status} {code_span(path)}" for status, path in unique_items[:max_files]]
        extra = len(unique_items) - len(shown)
        more = f" (+{extra} more)" if extra > 0 else ""
        lines.append(f"- **{area}** — {len(unique_items)} file(s): {', '.join(shown)}{more}")

    remaining_areas = len(ordered) - max_areas
    if remaining_areas > 0:
        lines.append(f"- …and {remaining_areas} more area(s) with changed files.")
    return lines


def load_assets(repo_root: Path) -> list[dict[str, str]]:
    assets: list[dict[str, str]] = []
    meta_path = os.environ.get("ASSET_META_FILE", "").strip()
    if meta_path:
        path = Path(meta_path)
        if path.is_file():
            try:
                for line in path.read_text(encoding="utf-8", errors="replace").splitlines():
                    if not line.strip() or line.startswith("#"):
                        continue
                    columns = line.split("\t")
                    if len(columns) < 3:
                        continue
                    filename, variant, size_raw = columns[0], columns[1], columns[2]
                    sha256 = columns[3] if len(columns) > 3 else ""
                    cert_sha256 = columns[4] if len(columns) > 4 else ""
                    cert_dn = columns[5] if len(columns) > 5 else ""
                    signing_label = columns[6] if len(columns) > 6 else ""
                    try:
                        size_bytes = int(size_raw)
                    except ValueError:
                        size_bytes = 0
                    assets.append(
                        {
                            "filename": filename,
                            "variant": variant,
                            "size_bytes": size_bytes,
                            "sha256": sha256,
                            "cert_sha256": cert_sha256,
                            "cert_dn": cert_dn,
                            "signing_label": signing_label,
                        }
                    )
            except OSError:
                pass

    if assets:
        return assets

    assets_dir = os.environ.get("RELEASE_ASSETS_DIR", "").strip()
    if not assets_dir:
        return assets
    directory = Path(assets_dir)
    if not directory.is_dir():
        return assets

    for apk in sorted(directory.glob("*.apk")):
        try:
            data = apk.read_bytes()
        except OSError:
            continue
        assets.append(
            {
                "filename": apk.name,
                "variant": "debug" if "-debug" in apk.name else "release",
                "size_bytes": len(data),
                "sha256": _sha256_bytes(data),
                "cert_sha256": "",
                "cert_dn": "",
                "signing_label": "",
            }
        )
    return assets


def _sha256_bytes(data: bytes) -> str:
    import hashlib

    return hashlib.sha256(data).hexdigest()


def read_extra_notes() -> str:
    notes_file = os.environ.get("EXTRA_NOTES_FILE", "").strip()
    if notes_file:
        path = Path(notes_file)
        if path.is_file():
            try:
                return path.read_text(encoding="utf-8", errors="replace").strip()
            except OSError:
                return ""
    return os.environ.get("EXTRA_NOTES", "").strip()


def build_changelog(repo_root: Path, requested_base: str) -> str:
    version_tag = os.environ.get("VERSION_TAG", "").strip() or "dev"
    release_title = os.environ.get("RELEASE_TITLE", "").strip() or f"Wirecat {version_tag}"
    version_name = os.environ.get("VERSION_NAME", "").strip()
    version_code = os.environ.get("VERSION_CODE", "").strip()
    min_sdk = os.environ.get("MIN_SDK", "").strip()
    target_sdk = os.environ.get("TARGET_SDK", "").strip()
    app_id = os.environ.get("APPLICATION_ID", "").strip()
    build_variant = os.environ.get("BUILD_VARIANT", "").strip()
    effective_variant = os.environ.get("EFFECTIVE_BUILD_VARIANT", "").strip()
    signing_status = os.environ.get("SIGNING_STATUS", "").strip() or "N/A"
    signing_cert = os.environ.get("SIGNING_CERT_SHA256", "").strip()
    github_environment = (
        os.environ.get("RELEASE_ENVIRONMENT", "").strip()
        or os.environ.get("GITHUB_ENVIRONMENT", "").strip()
        or "N/A"
    )

    head_commit = resolve_commit("HEAD", repo_root)
    head_sha = os.environ.get("GITHUB_SHA", "").strip() or (head_commit or "")
    head_short = head_sha[:7] if head_sha else "N/A"

    base_display, base_commit, single_root = detect_base_ref(repo_root, version_tag, requested_base)
    commits = get_commits(repo_root, base_commit, single_root)
    shortstat, changes = get_diff_info(repo_root, base_commit, single_root)
    assets = load_assets(repo_root)

    if not signing_cert:
        signing_cert = next((a["cert_sha256"] for a in assets if a.get("cert_sha256")), "")
    if not signing_cert:
        signing_cert = "N/A"

    for commit in commits:
        commit["category"] = categorize_commit(commit["subject"])

    repo_slug = get_repo_slug(repo_root)
    server_url = os.environ.get("GITHUB_SERVER_URL", "https://github.com").rstrip("/")
    run_id = os.environ.get("GITHUB_RUN_ID", "").strip()
    if repo_slug and run_id:
        run_url = f"{server_url}/{repo_slug}/actions/runs/{run_id}"
        actions_run = f"[Run #{run_id}]({run_url})"
    else:
        actions_run = "N/A (local dry run)"

    if version_name and version_code:
        app_version = f"{version_name} (versionCode {version_code})"
    elif version_name:
        app_version = version_name
    elif version_code:
        app_version = f"versionCode {version_code}"
    else:
        app_version = "N/A"

    if min_sdk and target_sdk:
        sdk_range = f"minSdk {min_sdk} / targetSdk {target_sdk}"
    elif min_sdk:
        sdk_range = f"minSdk {min_sdk}"
    elif target_sdk:
        sdk_range = f"targetSdk {target_sdk}"
    else:
        sdk_range = "N/A"

    if build_variant and effective_variant and build_variant != effective_variant:
        variant_display = f"{code_span(build_variant)} → {code_span(effective_variant)} (fallback)"
    else:
        variant_display = code_span(effective_variant or build_variant or "N/A")

    sections: list[str] = []

    extra_notes = read_extra_notes()
    if extra_notes:
        sections.append("## Custom Notes\n\n" + extra_notes)

    asset_summary = ", ".join(code_span(asset["filename"]) for asset in assets) if assets else "None"
    metadata_rows = [
        ("Release title", escape_table(release_title)),
        ("Version tag", code_span(version_tag)),
        ("Base ref", code_span(base_display) if base_display else "N/A"),
        ("Commit", code_span(head_short)),
        ("Build variant", variant_display),
        ("Signing status", escape_table(signing_status)),
        ("Signing certificate SHA-256", code_span(signing_cert)),
        ("App version", escape_table(app_version)),
        ("SDK range", escape_table(sdk_range)),
        ("Application ID", code_span(app_id) if app_id else "N/A"),
        ("GitHub environment", code_span(github_environment)),
        ("Actions run", actions_run),
        ("Uploaded assets", asset_summary),
    ]
    if assets:
        per_asset_rows = "<br>".join(
            f"{code_span(asset['filename'])} — {escape_table(format_asset_size(asset['size_bytes']))} — "
            f"SHA-256 {code_span(asset['sha256'] or 'N/A')}"
            for asset in assets
        )
        metadata_rows.append(("Asset details", per_asset_rows))

    metadata_lines = ["## Release & Build Metadata", "", "| Field | Value |", "| --- | --- |"]
    metadata_lines.extend(f"| {field} | {value} |" for field, value in metadata_rows)
    if assets:
        metadata_lines.extend(
            [
                "",
                "### Assets",
                "",
                "| Asset | Variant | Size | APK SHA-256 | Signing | Certificate SHA-256 |",
                "| --- | --- | ---: | --- | --- | --- |",
            ]
        )
        for asset in assets:
            metadata_lines.append(
                "| "
                + " | ".join(
                    [
                        code_span(asset["filename"]),
                        escape_table(asset["variant"] or "N/A"),
                        escape_table(format_asset_size(asset["size_bytes"])),
                        code_span(asset["sha256"] or "N/A"),
                        escape_table(asset["signing_label"] or "N/A"),
                        code_span(asset["cert_sha256"] or "N/A"),
                    ]
                )
                + " |"
            )
    sections.append("\n".join(metadata_lines))

    categorized: dict[str, list[dict[str, str]]] = {name: [] for name in CATEGORY_ORDER}
    for commit in commits:
        categorized.setdefault(commit["category"], []).append(commit)

    category_lines = ["## Categorized Updates", ""]
    any_category = False
    for category in CATEGORY_ORDER:
        items = categorized.get(category, [])
        if not items:
            continue
        any_category = True
        category_lines.append(f"### {category}")
        category_lines.append("")
        for commit in items:
            category_lines.append(f"- {code_span(commit['short'])} — {escape_md(commit['subject'])}")
        category_lines.append("")
    if not any_category:
        category_lines.append("_No commits found in the selected range._")
        category_lines.append("")
    sections.append("\n".join(category_lines).rstrip())

    added_languages, updated_languages = detect_language_changes(changes)
    highlight_lines = ["## Detected Change Highlights", ""]
    if shortstat:
        highlight_lines.append(f"- **Overall diff:** {escape_table(shortstat)}")
    else:
        highlight_lines.append("- **Overall diff:** No file changes in the selected range.")
    if added_languages or updated_languages:
        parts: list[str] = []
        if added_languages:
            parts.append("Added: " + ", ".join(added_languages))
        if updated_languages:
            parts.append("Updated: " + ", ".join(updated_languages))
        highlight_lines.append("- **Language resources:** " + "; ".join(parts))
    else:
        highlight_lines.append("- **Language resources:** No localization resource changes detected.")

    area_lines = build_area_highlights(changes)
    if area_lines:
        highlight_lines.append("- **Key modified areas:**")
        highlight_lines.extend("  " + line for line in area_lines)
    else:
        highlight_lines.append("- **Key modified areas:** No changed files in the selected range.")
    sections.append("\n".join(highlight_lines))

    history_lines = ["## Full Commit History", ""]
    if base_display and base_commit and repo_slug and not single_root:
        encoded_base = quote(base_display, safe="/-._")
        compare_url = f"{server_url}/{repo_slug}/compare/{encoded_base}...{head_sha or head_commit}"
        history_lines.append(f"**Compare:** [Compare `{base_display}`...`{head_short}`]({compare_url})")
        history_lines.append("")
    history_lines.append("<details>")
    history_lines.append(f"<summary>Full commit log ({len(commits)} commits)</summary>")
    history_lines.append("")
    if commits:
        for commit in commits:
            parts = [code_span(commit["short"])]
            if commit["date"]:
                parts.append(commit["date"])
            if commit["author"]:
                parts.append(escape_md(commit["author"]))
            parts.append(escape_md(commit["subject"]))
            history_lines.append("- " + " — ".join(parts))
    else:
        history_lines.append("_No commits in range._")
    history_lines.append("")
    history_lines.append("</details>")
    sections.append("\n".join(history_lines))

    return "\n\n".join(sections).rstrip() + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Generate Wirecat release changelog from Git history")
    parser.add_argument("--output", default=os.environ.get("CHANGELOG_FILE", ""), help="Output Markdown file")
    parser.add_argument("--base-ref", default="", help="Override BASE_REF environment variable")
    parser.add_argument("--repo-root", default=os.environ.get("GITHUB_WORKSPACE", "."), help="Git repository root")
    args = parser.parse_args()

    repo_root = Path(args.repo_root).resolve()
    requested_base = args.base_ref.strip() or os.environ.get("BASE_REF", "").strip()
    markdown = build_changelog(repo_root, requested_base)

    if args.output:
        output_path = Path(args.output)
        output_path.parent.mkdir(parents=True, exist_ok=True)
        output_path.write_text(markdown, encoding="utf-8")
        print(f"Changelog written to {output_path}")
    else:
        sys.stdout.write(markdown)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
