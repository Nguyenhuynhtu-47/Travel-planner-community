#!/usr/bin/env python3
"""CI attestation, component baselines and deployment records; stdlib only."""
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

REPOSITORY = "Nguyenhuynhtu-47/Travel-planner-community"
CI_PATH = ".github/workflows/ci-pipeline.yml"
CHECKS = {
    "Java static analysis", "Backend tests, coverage and JAR",
    "Flutter web analyze, test and build", "Flutter mobile analyze, test and build",
    "Secrets and HIGH/CRITICAL vulnerabilities",
}


def api(path, data=None, optional=False):
    request = urllib.request.Request(
        f"https://api.github.com/repos/{REPOSITORY}/{path}",
        data=None if data is None else json.dumps(data).encode(),
        headers={"Authorization": f"Bearer {os.environ['GH_TOKEN']}",
                 "Accept": "application/vnd.github+json", "Content-Type": "application/json",
                 "X-GitHub-Api-Version": "2022-11-28"},
    )
    # Retry read requests only. Never duplicate a deployment POST after an ambiguous failure.
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                return json.load(response)
        except urllib.error.HTTPError as exc:
            if optional and exc.code == 404:
                return None
            if data is not None or exc.code not in (429, 500, 502, 503, 504) or attempt == 2:
                raise RuntimeError(f"GitHub API failed: HTTP {exc.code} ({path.split('?')[0]})") from None
        except urllib.error.URLError:
            if data is not None or attempt == 2:
                raise RuntimeError("GitHub API transport failure") from None
        time.sleep(3 * (attempt + 1))


def git(*args, check=True):
    return subprocess.run(["git", *args], text=True, capture_output=True, check=check)


def ancestor(older, newer):
    return git("merge-base", "--is-ancestor", older, newer, check=False).returncode == 0


def output(name, value):
    text = str(value).lower() if isinstance(value, bool) else str(value)
    if "\n" in text:
        raise RuntimeError("Invalid multiline output")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as stream:
        stream.write(f"{name}={text}\n")


def validate_run(run, workflow_id, sha):
    if not (run["workflow_id"] == workflow_id and run["path"] == CI_PATH
            and run["event"] == "push" and run["head_branch"] == "main"
            and run["head_sha"] == sha and run["conclusion"] == "success"
            and run["status"] == "completed"
            and run["head_repository"]["full_name"].lower() == REPOSITORY.lower()):
        raise RuntimeError("Selected commit has no matching successful main-push CI attestation")
    jobs = []
    for page in range(1, 11):
        part = api(f"actions/runs/{run['id']}/attempts/{run['run_attempt']}/jobs?per_page=100&page={page}")["jobs"]
        jobs.extend(part)
        if len(part) < 100:
            break
    if {job["name"] for job in jobs} != CHECKS or any(job["conclusion"] != "success" for job in jobs):
        raise RuntimeError("CI must contain exactly the five expected successful jobs; skipped jobs are rejected")


def baseline(component):
    # Dedicated task and payload exclude GitHub Environment's automatic deployment records.
    for page in range(1, 11):
        records = api(f"deployments?environment=production&task=cd-{component}&per_page=100&page={page}")
        for record in records:
            payload = record.get("payload") or {}
            if not isinstance(payload, dict) or payload.get("manager") != "travel-planner-cd-v1":
                continue
            statuses = api(f"deployments/{record['id']}/statuses?per_page=1")
            if statuses and statuses[0]["state"] == "success":
                return record["sha"]
        if len(records) < 100:
            return None
    # Safe fallback: no trusted baseline means a rebuild, never a guessed HEAD~1.
    return None


def tag_sha(tag):
    ref = api("git/ref/tags/" + urllib.parse.quote(tag, safe=""))
    obj = ref["object"]
    for _ in range(5):
        if obj["type"] == "commit":
            return obj["sha"]
        if obj["type"] != "tag":
            break
        obj = api(f"git/tags/{obj['sha']}")["object"]
    raise RuntimeError("Tag does not resolve to a commit")


def plan():
    if os.environ["GITHUB_REPOSITORY"].lower() != REPOSITORY.lower():
        raise RuntimeError("Unexpected repository")
    event = json.loads(Path(os.environ["GITHUB_EVENT_PATH"]).read_text())
    manual = os.environ["GITHUB_EVENT_NAME"] == "workflow_dispatch"
    inputs = event.get("inputs", {}) if manual else {}
    mode = inputs.get("operation", "deploy")
    if mode not in ("deploy", "rollback", "release"):
        raise RuntimeError("Invalid operation")
    if manual and os.environ["GITHUB_REF"] != "refs/heads/main":
        raise RuntimeError("Dispatch must run the CD workflow from main")
    workflow = api("actions/workflows/ci-pipeline.yml")
    if manual:
        sha = inputs.get("commit", "")
        if not re.fullmatch(r"[0-9a-f]{40}", sha):
            raise RuntimeError("Manual dispatch requires a complete lowercase commit SHA")
        runs = api(f"actions/workflows/{workflow['id']}/runs?head_sha={sha}&branch=main&event=push&per_page=100")["workflow_runs"]
        if not runs:
            raise RuntimeError("No main-push CI run for this SHA; rerun CI for that commit first")
        # The latest run must be green, not just an older success before a later failed rerun.
        run = api(f"actions/runs/{max(runs, key=lambda item: item['id'])['id']}")
    else:
        source = event["workflow_run"]
        sha = source["head_sha"]
        run = api(f"actions/runs/{source['id']}")
    validate_run(run, workflow["id"], sha)
    main_sha = api("git/ref/heads/main")["object"]["sha"]
    # checkout fetch-depth:0 already fetched main history. Fail closed if main
    # advanced beyond that snapshot; do not add persistent Git credentials.
    git("cat-file", "-e", main_sha)
    if not ancestor(git("rev-parse", "HEAD").stdout.strip(), main_sha):
        raise RuntimeError("Control workflow revision must be in trusted main history")
    if not ancestor(sha, main_sha):
        raise RuntimeError("Commit is not in main history")
    if mode == "deploy" and sha != main_sha:
        raise RuntimeError("Refusing stale deploy; use an explicitly selected rollback/release")
    output("sha", sha)
    output("operation", mode)
    output("ci_run", run["id"])
    version_text = git("show", f"{sha}:Travel_Planner/frontend/mobile/pubspec.yaml").stdout
    version = re.search(r"^version:\s*(\d+\.\d+\.\d+)\+(\d+)\s*$", version_text, re.M)
    if not version:
        raise RuntimeError("Mobile version must use x.y.z+integer in pubspec.yaml")
    output("version", version[1])
    output("version_code", version[2])
    release_tag = inputs.get("release_tag", "")
    if mode == "release":
        if release_tag != "v" + version[1] or tag_sha(release_tag) != sha:
            raise RuntimeError("Release requires an existing v<pubspec version> tag pointing at this CI-approved SHA")
        if api("releases/tags/" + release_tag, optional=True) is not None:
            raise RuntimeError("Release already exists, including drafts; refusing to overwrite")
        for page in range(1, 11):
            releases = api(f"releases?per_page=100&page={page}")
            for release in releases:
                previous = re.search(r"Android versionCode: (\d+)", release.get("body") or "")
                if previous and int(version[2]) <= int(previous[1]):
                    raise RuntimeError("Android versionCode must increase over previous published/draft APK releases")
            if len(releases) < 100:
                break
            if page == 10:
                raise RuntimeError("Release history limit reached; review versionCode manually before extending")
    elif release_tag:
        raise RuntimeError("release_tag is only valid for release operation")
    output("release_tag", release_tag)
    for component in ("backend", "web", "mobile"):
        forced = str(inputs.get("force_" + component, "false")).lower() == "true"
        base = baseline(component)
        trusted = bool(base and re.fullmatch(r"[0-9a-f]{40}", base)
                       and git("cat-file", "-e", base, check=False).returncode == 0
                       and ancestor(base, sha))
        changed = set(git("diff", "--name-only", base, sha).stdout.splitlines()) if trusted else None
        if changed is not None:
            changed = {path for path in changed if not path.lower().endswith(".md")}
        shared = (".github/workflows/", "Travel_Planner/docker/scripts/cd-control.py")
        prefixes = {
            "backend": ("Travel_Planner/backend/", "Travel_Planner/docker/compose.yaml",
                        "Travel_Planner/docker/scripts/deploy.sh", "Travel_Planner/docker/scripts/transport.sh"),
            "web": ("Travel_Planner/frontend/web/", "Travel_Planner/docker/scripts/deploy.sh",
                    "Travel_Planner/docker/scripts/transport.sh"),
            "mobile": ("Travel_Planner/frontend/mobile/",),
        }
        needed = forced or changed is None or any(
            path.startswith(shared + prefixes[component]) or path.startswith(".gitleaks")
            for path in (changed or ())
        )
        if mode == "rollback":
            needed = forced and component != "mobile"
        elif mode == "release":
            needed = component == "mobile"
        output(component, needed)
        print(f"{component}: selected={needed}, baseline={base or 'unknown (safe rebuild)'}")
    if mode == "rollback" and not any(str(inputs.get("force_" + item, "false")).lower() == "true" for item in ("backend", "web")):
        raise RuntimeError("Rollback must explicitly select Backend and/or Web")


def record():
    component, sha = os.environ["COMPONENT"], os.environ["TARGET_SHA"]
    if component not in ("backend", "web", "mobile") or not re.fullmatch(r"[0-9a-f]{40}", sha):
        raise RuntimeError("Invalid deployment record")
    record = api("deployments", {
        "ref": sha, "task": "cd-" + component, "environment": "production",
        "auto_merge": False, "required_contexts": [], "production_environment": True,
        "payload": {"manager": "travel-planner-cd-v1", "artifact": os.environ.get("DEPLOY_ARTIFACT", ""),
                    "ci_run": os.environ["CI_RUN"], "cd_run": os.environ["GITHUB_RUN_ID"]},
        "description": "CD after exact main-push CI verification",
    })
    output("deployment_id", record["id"])
    status(record["id"], "in_progress")


def status(deployment_id, state):
    if not str(deployment_id).isdigit() or state not in ("in_progress", "success", "failure"):
        raise RuntimeError("Invalid deployment status")
    api(f"deployments/{deployment_id}/statuses", {
        "state": state, "auto_inactive": False,
        "log_url": f"https://github.com/{REPOSITORY}/actions/runs/{os.environ['GITHUB_RUN_ID']}",
        "description": "Component delivery " + state,
    })


def verify_release():
    sha = os.environ["TARGET_SHA"]
    workflow = api("actions/workflows/ci-pipeline.yml")
    validate_run(api(f"actions/runs/{int(os.environ['CI_RUN'])}"), workflow["id"], sha)
    tag = os.environ["RELEASE_TAG"]
    if not re.fullmatch(r"v\d+\.\d+\.\d+", tag) or tag_sha(tag) != sha:
        raise RuntimeError("Release tag changed after preparation")
    if api("releases/tags/" + tag, optional=True) is not None:
        raise RuntimeError("Release already exists; refusing to overwrite")


if __name__ == "__main__":
    try:
        if sys.argv[1] == "plan":
            plan()
        elif sys.argv[1] == "begin":
            record()
        elif sys.argv[1] == "finish":
            status(os.environ["DEPLOYMENT_ID"], os.environ["DEPLOYMENT_STATE"])
        elif sys.argv[1] == "verify-release":
            verify_release()
        else:
            raise RuntimeError("Unknown command")
    except (RuntimeError, KeyError, subprocess.CalledProcessError) as error:
        # No response bodies, environment values, credentials or tracebacks in logs.
        print(f"::error::{error}", file=sys.stderr)
        sys.exit(1)
