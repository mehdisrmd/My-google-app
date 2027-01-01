#!/usr/bin/env python3
"""Safely delete old/expired GitHub Actions artifacts.

ONE logic, two entry points: this script is run directly (central mode) and
by cleanup-artifacts.yml (per-repo mode). Do not fork the selection logic
into the workflow YAML.

Token coverage (read before activating):
  * Per-repo mode (the workflow): the built-in ``github.token`` can only
    touch the repository the workflow runs in. To cover all three repos
    (mehdisrmd/general-glass, mehdisrmd/My-google-app,
    mehdisrmd/Bale-YouTube-Downloader) install BOTH files in EACH repo:
    this script at .github/scripts/cleanup_artifacts.py and the workflow
    at .github/workflows/cleanup-artifacts.yml. The workflow sets
    REPOS=<its own repo>, matching the token's scope.
  * Central mode (this script run from cron/hook): GH_TOKEN must be a
    fine-grained PAT with Actions read/write on all three repos, and
    REPOS defaults to all three. A token scoped to fewer repos will get
    404/403 for the rest; those repos are skipped, reported, and the run
    exits non-zero -- it never silently claims full coverage.

Safety defaults:
  * Dry-run is the DEFAULT. Nothing is deleted without --execute.
  * The newest successful artifact per (workflow, branch, artifact name)
    is always preserved, however old. Artifacts of still-running runs,
    release-event runs, and runs that cannot be looked up are preserved.
  * Candidates are artifacts that are expired OR older than KEEP_DAYS.
  * Deletions are capped per repo and in total; oldest go first.
  * Pagination is followed to completion, de-duplicated by artifact id,
    and checked against total_count; an incomplete listing aborts
    deletions for that repo instead of guessing.
  * Every artifact is re-fetched and re-validated immediately before its
    DELETE. 403/429 stop the whole run; 404 skips just that item/repo.
  * Logs carry artifact id + reason only. The token and signed download
    URLs (archive_download_url) are never printed.
"""
import argparse
import datetime
import json
import os
import re
import sys
import urllib.error
import urllib.request

DEFAULT_REPOS = [
    "mehdisrmd/general-glass",
    "mehdisrmd/My-google-app",
    "mehdisrmd/Bale-YouTube-Downloader",
]
REPO_RE = re.compile(r"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
PER_PAGE = 100
MAX_PAGES = 1000


class ApiError(Exception):
    def __init__(self, status, retry_after=None, rate_remaining=None):
        super().__init__(f"HTTP {status}")
        self.status = status
        self.retry_after = retry_after
        self.rate_remaining = rate_remaining

    @property
    def fatal(self):
        # 403 = no permission (or secondary rate limit), 429 = rate limit.
        # Either way: stop, do not hammer the API or half-clean other repos.
        return self.status in (403, 429)


class ConfigError(Exception):
    pass


def parse_int(value, label, lo, hi):
    try:
        n = int(str(value), 10)
    except (TypeError, ValueError):
        raise ConfigError(f"{label} must be an integer, got {value!r}")
    if not lo <= n <= hi:
        raise ConfigError(f"{label} must be between {lo} and {hi}, got {n}")
    return n


def clean(text, limit=120):
    """One-line, control-char-free rendering for logs."""
    s = re.sub(r"[\x00-\x1f\x7f]+", " ", str(text or ""))
    return s[:limit]


def parse_time(value):
    try:
        return datetime.datetime.fromisoformat(str(value).replace("Z", "+00:00"))
    except ValueError:
        return None


class GitHub:
    def __init__(self, token, base_url):
        self.token = token
        self.base = base_url.rstrip("/")

    def api(self, method, path):
        req = urllib.request.Request(
            self.base + path,
            method=method,
            headers={
                "Authorization": "Bearer " + self.token,
                "Accept": "application/vnd.github+json",
                "X-GitHub-Api-Version": "2022-11-28",
                "User-Agent": "muse-artifact-cleanup",
            },
        )
        try:
            with urllib.request.urlopen(req, timeout=30) as resp:
                body = resp.read()
                return json.loads(body) if body else {}
        except urllib.error.HTTPError as e:
            # Never log the response body: it may echo URLs. Status only.
            raise ApiError(
                e.code,
                retry_after=e.headers.get("Retry-After"),
                rate_remaining=e.headers.get("X-RateLimit-Remaining"),
            )
        except urllib.error.URLError as e:
            raise ApiError(0) from e


def list_all_artifacts(gh, repo):
    """Full pagination, dedupe by id, verified against total_count.

    Returns (artifacts, complete). complete=False means the listing could
    not be proven whole; the caller must not delete from it.
    """
    by_id = {}
    duplicates = 0
    total_count = None
    page = 1
    while page <= MAX_PAGES:
        data = gh.api(
            "GET", f"/repos/{repo}/actions/artifacts?per_page={PER_PAGE}&page={page}"
        )
        batch = data.get("artifacts") or []
        tc = data.get("total_count")
        if isinstance(tc, int):
            if total_count is not None and tc != total_count:
                print(f"  warn: total_count changed {total_count} -> {tc} while paging")
            total_count = tc
        for art in batch:
            aid = art.get("id")
            if aid in by_id:
                duplicates += 1
            else:
                by_id[aid] = art
        if not batch:
            break
        if total_count is not None and len(by_id) >= total_count:
            break
        page += 1
    else:
        print(f"  warn: stopped after {MAX_PAGES} pages")
    if duplicates:
        print(f"  note: {duplicates} duplicate artifact(s) across pages ignored")
    complete = total_count is not None and len(by_id) >= total_count
    if not complete:
        print(
            f"  warn: listing incomplete: got {len(by_id)} unique, "
            f"total_count={total_count}"
        )
    return list(by_id.values()), complete


def get_run(gh, repo, run_id, cache):
    """Workflow-run lookup, cached. None = run gone (404) -> unknown."""
    if run_id in cache:
        return cache[run_id]
    try:
        run = gh.api("GET", f"/repos/{repo}/actions/runs/{run_id}")
    except ApiError as e:
        if e.status == 404:
            run = None
        else:
            raise
    cache[run_id] = run
    return run


def classify(gh, repo, artifacts, cutoff, run_cache):
    """Split artifacts into (candidates, preserved) with reasons.

    Candidate: expired, or older than cutoff -- unless preserved.
    Preserved: newest successful per (workflow, branch, name); artifact of
    a running run; release-event run; run that cannot be verified.
    """
    info = {}  # artifact id -> dict(run=..., workflow=..., branch=...)
    for art in artifacts:
        wr = art.get("workflow_run") or {}
        run = None
        if wr.get("id") is not None and not art.get("expired"):
            run = get_run(gh, repo, wr["id"], run_cache)
        info[art["id"]] = {
            "run": run,
            "workflow": (run or {}).get("workflow_id"),
            "branch": (run or {}).get("head_branch") or wr.get("head_branch") or "?",
        }

    # Newest successful artifact per (workflow, branch, name).
    newest_ok = {}
    for art in artifacts:
        meta = info[art["id"]]
        run = meta["run"]
        if art.get("expired") or not run or run.get("conclusion") != "success":
            continue
        key = (meta["workflow"], meta["branch"], art.get("name"))
        rank = (parse_time(art.get("created_at")) or datetime.datetime.min.replace(
            tzinfo=datetime.timezone.utc), art["id"])
        if key not in newest_ok or rank > newest_ok[key][0]:
            newest_ok[key] = (rank, art["id"])
    protected = {aid for _, aid in newest_ok.values()}

    candidates, preserved = [], []
    for art in artifacts:
        meta = info[art["id"]]
        run = meta["run"]
        created = parse_time(art.get("created_at"))
        if art.get("expired"):
            candidates.append((art, "expired"))
        elif art["id"] in protected:
            preserved.append((art, "newest-successful workflow/branch/name"))
        elif run is None:
            preserved.append((art, "workflow run unverifiable (404/no run)"))
        elif run.get("status") != "completed":
            preserved.append((art, f"run still {clean(run.get('status'))}"))
        elif run.get("event") == "release":
            preserved.append((art, "release-event run"))
        elif created is None:
            preserved.append((art, "unparseable created_at"))
        elif created < cutoff:
            candidates.append((art, f"older than keep window ({art.get('created_at')})"))
        else:
            preserved.append((art, "within keep window"))
    # Oldest first, so a capped run frees the stalest artifacts.
    candidates.sort(key=lambda t: (parse_time(t[0].get("created_at"))
                                   or datetime.datetime.max.replace(
                                       tzinfo=datetime.timezone.utc), t[0]["id"]))
    return candidates, preserved


def revalidate(gh, repo, art, cutoff, run_cache):
    """Re-fetch one artifact right before DELETE; True only if it is still
    the same artifact and still a candidate. Raises ApiError on 403/429;
    a 404 means someone else already removed it -> False."""
    try:
        fresh = gh.api("GET", f"/repos/{repo}/actions/artifacts/{art['id']}")
    except ApiError as e:
        if e.status == 404:
            print(f"  skip id={art['id']}: already gone (404 on recheck)")
            return False
        raise
    if (fresh.get("name") != art.get("name")
            or fresh.get("created_at") != art.get("created_at")
            or (fresh.get("workflow_run") or {}).get("id")
            != (art.get("workflow_run") or {}).get("id")):
        print(f"  skip id={art['id']}: changed since listing")
        return False
    if fresh.get("expired"):
        return True
    created = parse_time(fresh.get("created_at"))
    if created is None or created >= cutoff:
        print(f"  skip id={art['id']}: no longer older than keep window")
        return False
    wr = fresh.get("workflow_run") or {}
    if wr.get("id") is not None:
        # Bypass the cache: run state may have changed since listing.
        run_cache.pop(wr["id"], None)
        run = get_run(gh, repo, wr["id"], run_cache)
        if run is None or run.get("status") != "completed" \
                or run.get("event") == "release":
            print(f"  skip id={art['id']}: run state changed/unverifiable")
            return False
    return True


def run_cleanup(gh, repos, keep_days, execute, cap_repo, cap_total):
    cutoff = datetime.datetime.now(datetime.timezone.utc) - datetime.timedelta(
        days=keep_days)
    mode = "EXECUTE" if execute else "DRY-RUN (default; pass --execute to delete)"
    print(f"mode={mode} keep_days={keep_days} cap_per_repo={cap_repo} "
          f"cap_total={cap_total} repos={','.join(repos)}")
    deleted = freed = 0
    partial = False
    for repo in repos:
        try:
            artifacts, complete = list_all_artifacts(gh, repo)
        except ApiError as e:
            if e.fatal:
                raise
            print(f"{repo}: listing failed HTTP {e.status}; repo skipped")
            partial = True
            continue
        size = sum(a.get("size_in_bytes") or 0 for a in artifacts)
        print(f"{repo}: {len(artifacts)} artifacts, {size / 1048576:.1f} MiB")
        if not complete:
            print(f"{repo}: incomplete listing; no deletions from this repo")
            partial = True
            continue
        run_cache = {}
        candidates, preserved = classify(gh, repo, artifacts, cutoff, run_cache)
        print(f"  candidates={len(candidates)} preserved={len(preserved)}")
        done_here = 0
        for art, reason in candidates:
            if done_here >= cap_repo or deleted >= cap_total:
                print(f"  cap reached; remaining candidates left for next run")
                break
            label = (f"id={art['id']} name={clean(art.get('name'))!r} "
                     f"size={(art.get('size_in_bytes') or 0) / 1048576:.1f}MiB "
                     f"reason={reason}")
            if not execute:
                print(f"  would delete {label}")
                done_here += 1
                deleted += 1
                freed += art.get("size_in_bytes") or 0
                continue
            if not revalidate(gh, repo, art, cutoff, run_cache):
                continue
            try:
                gh.api("DELETE", f"/repos/{repo}/actions/artifacts/{art['id']}")
            except ApiError as e:
                if e.fatal:
                    raise
                if e.status == 404:
                    print(f"  skip {label}: 404 on delete")
                    continue
                print(f"  FAILED {label}: HTTP {e.status}")
                partial = True
                continue
            print(f"  deleted {label}")
            done_here += 1
            deleted += 1
            freed += art.get("size_in_bytes") or 0
    verb = "freed" if execute else "would free"
    print(f"{verb} {freed / 1048576:.1f} MiB from {deleted} artifact(s)"
          + (" [PARTIAL: some repos/items skipped]" if partial else ""))
    return 1 if partial else 0


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    group = p.add_mutually_exclusive_group()
    group.add_argument("--dry-run", action="store_true",
                       help="list only (this is the default)")
    group.add_argument("--execute", action="store_true",
                       help="actually delete; without it nothing is deleted")
    p.add_argument("--repo", action="append", dest="repos",
                   help="owner/repo (repeatable); default: REPOS env or the "
                        "three mehdisrmd repos")
    p.add_argument("--keep-days", default=os.environ.get("KEEP_DAYS", "7"))
    p.add_argument("--max-delete-per-repo",
                   default=os.environ.get("MAX_DELETE_PER_REPO", "50"))
    p.add_argument("--max-delete-total",
                   default=os.environ.get("MAX_DELETE_TOTAL", "100"))
    args = p.parse_args(argv)

    try:
        keep_days = parse_int(args.keep_days, "KEEP_DAYS", 1, 365)
        cap_repo = parse_int(args.max_delete_per_repo, "MAX_DELETE_PER_REPO", 1, 1000)
        cap_total = parse_int(args.max_delete_total, "MAX_DELETE_TOTAL", 1, 5000)
        if cap_total < cap_repo:
            raise ConfigError("MAX_DELETE_TOTAL must be >= MAX_DELETE_PER_REPO")
        raw_repos = args.repos or [
            r.strip() for r in os.environ.get("REPOS", "").split(",") if r.strip()
        ] or DEFAULT_REPOS
        repos = list(dict.fromkeys(raw_repos))  # dedupe, keep order
        if len(repos) > 20 or any(not REPO_RE.match(r) for r in repos):
            raise ConfigError(f"invalid repo list: {repos!r}")
        base = os.environ.get("GH_API_URL", "https://api.github.com")
        # The token must never be sent to an arbitrary host. Only the real
        # API, or a localhost mock for offline dry-run tests.
        if base.rstrip("/") != "https://api.github.com" and not re.match(
                r"^http://(127\.0\.0\.1|localhost)(:\d+)?$", base.rstrip("/")):
            raise ConfigError("GH_API_URL must be https://api.github.com "
                              "(or http://127.0.0.1:<port> for local tests)")
    except ConfigError as e:
        print(f"config error: {e}", file=sys.stderr)
        return 2

    token = os.environ.get("GH_TOKEN", "")
    if not token:
        print("GH_TOKEN missing; refusing to run (even dry-run needs to list "
              "private repos). Token is read from env only, never stored.",
              file=sys.stderr)
        return 2

    gh = GitHub(token, base)
    try:
        return run_cleanup(gh, repos, keep_days, args.execute, cap_repo, cap_total)
    except ApiError as e:
        if e.status == 429 or (e.status == 403 and e.rate_remaining == "0"):
            print(f"rate limited (HTTP {e.status}, Retry-After={e.retry_after}); "
                  "stopping whole run, retry later", file=sys.stderr)
        elif e.status == 403:
            print("HTTP 403: token lacks Actions permission for a repo in "
                  "scope; stopping whole run. Check token coverage (see "
                  "header: github.token = own repo only).", file=sys.stderr)
        elif e.status == 0:
            print("network error talking to GitHub API; stopping", file=sys.stderr)
        else:
            print(f"GitHub API HTTP {e.status}; stopping", file=sys.stderr)
        return 3


if __name__ == "__main__":
    sys.exit(main())
