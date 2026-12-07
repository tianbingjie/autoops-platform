#!/usr/bin/env python3
"""Minimal isolated AutoOps Ansible runner using only the Python standard library."""

import json
import os
import re
import signal
import subprocess
import tempfile
import time
import urllib.error
import urllib.request
from pathlib import Path


API_URL = os.environ.get("AUTOOPS_URL", "http://127.0.0.1:8080").rstrip("/")
RUNNER_ID = os.environ.get("RUNNER_ID", "")
RUNNER_TOKEN = os.environ.get("RUNNER_TOKEN", "")
PLAYBOOK_ROOT = Path(os.environ.get("PLAYBOOK_ROOT", "/opt/autoops/ansible/revisions")).resolve()
SSH_USER = os.environ.get("ANSIBLE_SSH_USER", "autoops")
PRIVATE_KEY = os.environ.get("ANSIBLE_PRIVATE_KEY_FILE", "/run/secrets/ansible_ssh_key")
POLL_SECONDS = int(os.environ.get("RUNNER_POLL_SECONDS", "5"))
TASK_TIMEOUT = int(os.environ.get("RUNNER_TASK_TIMEOUT_SECONDS", "900"))
MAX_OUTPUT = 4000
RECAP_LINE = re.compile(
    r"^(?P<alias>[^\s:]+)\s*:\s*ok=(?P<ok>\d+)\s+changed=(?P<changed>\d+)\s+"
    r"unreachable=(?P<unreachable>\d+)\s+failed=(?P<failed>\d+)", re.MULTILINE
)


def api(method, path, payload=None, lease_token=None):
    headers = {"X-Runner-Id": RUNNER_ID, "X-Runner-Token": RUNNER_TOKEN}
    if lease_token:
        headers["X-Lease-Token"] = lease_token
    body = None
    if payload is not None:
        body = json.dumps(payload).encode("utf-8")
        headers["Content-Type"] = "application/json"
    request = urllib.request.Request(API_URL + path, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(request, timeout=20) as response:
            data = response.read()
            return None if not data else json.loads(data)
    except urllib.error.HTTPError as error:
        if error.code == 204:
            return None
        message = error.read().decode("utf-8", errors="replace")[:1000]
        raise RuntimeError(f"API {method} {path} failed with {error.code}: {message}") from error


def safe_playbook(task):
    revision = task["gitRevision"]
    relative = task["playbookPath"]
    if not re.fullmatch(r"[A-Za-z0-9._-]+", revision) or ".." in relative or relative.startswith("/"):
        raise ValueError("unsafe playbook reference")
    path = (PLAYBOOK_ROOT / revision / relative).resolve()
    expected_root = (PLAYBOOK_ROOT / revision).resolve()
    if expected_root not in path.parents or not path.is_file():
        raise ValueError("playbook is outside the immutable revision root or does not exist")
    return path


def write_inventory(targets, directory):
    inventory = Path(directory) / "inventory.ini"
    lines = ["[managed]"]
    aliases = {}
    for index, target in enumerate(targets):
        alias = f"host_{index}_{re.sub(r'[^A-Za-z0-9_]', '_', target['assetCode'])}"
        aliases[alias] = target["assetCode"]
        lines.append(
            f"{alias} ansible_host={target['managementIp']} ansible_port={int(target['sshPort'])} "
            f"ansible_user={SSH_USER}"
        )
    inventory.write_text("\n".join(lines) + "\n", encoding="utf-8")
    os.chmod(inventory, 0o600)
    return inventory, aliases


def parse_recap(output, aliases, exit_code, canceled=False):
    parsed = {}
    for match in RECAP_LINE.finditer(output or ""):
        asset_code = aliases.get(match.group("alias"))
        if not asset_code:
            continue
        unreachable = int(match.group("unreachable"))
        failed = int(match.group("failed"))
        status = "UNREACHABLE" if unreachable else ("FAILED" if failed else "SUCCEEDED")
        parsed[asset_code] = {
            "assetCode": asset_code, "status": status,
            "changed": int(match.group("changed")) > 0,
            "summary": f"ok={match.group('ok')} changed={match.group('changed')} "
                       f"unreachable={unreachable} failed={failed}",
        }
    fallback = "SKIPPED" if canceled else ("SUCCEEDED" if exit_code == 0 else "FAILED")
    for asset_code in aliases.values():
        parsed.setdefault(asset_code, {"assetCode": asset_code, "status": fallback, "changed": False,
                                       "summary": "no Ansible recap; see output excerpt"})
    return parsed


def run_batch(task, playbook, targets, workdir, deadline):
        inventory, aliases = write_inventory(targets, workdir)
        max_concurrency = max(1, min(int(task.get("maxConcurrency") or 20), len(targets)))
        command = [
            "ansible-playbook", "-i", str(inventory), str(playbook),
            "--forks", str(max_concurrency),
            "--private-key", PRIVATE_KEY, "--extra-vars", json.dumps(task.get("parameters") or {}),
        ]
        environment = os.environ.copy()
        environment["ANSIBLE_HOST_KEY_CHECKING"] = environment.get("ANSIBLE_HOST_KEY_CHECKING", "True")
        environment["ANSIBLE_RETRY_FILES_ENABLED"] = "False"
        process = subprocess.Popen(
            command, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
            cwd=workdir, env=environment, start_new_session=True,
        )
        canceled = False
        while process.poll() is None:
            if time.monotonic() > deadline:
                os.killpg(process.pid, signal.SIGTERM)
                canceled = True
                break
            time.sleep(2)
            control = api("GET", f"/api/runner-work/jobs/{task['jobId']}/control", lease_token=task["leaseToken"])
            if control and control.get("cancelRequested"):
                os.killpg(process.pid, signal.SIGTERM)
                canceled = True
                break
        try:
            output, _ = process.communicate(timeout=10)
        except subprocess.TimeoutExpired:
            os.killpg(process.pid, signal.SIGKILL)
            output, _ = process.communicate()
        code = process.returncode if process.returncode is not None else 143
        parsed = parse_recap(output, aliases, code, canceled)
        return code, canceled, output or "", parsed


def execute(task):
    playbook = safe_playbook(task)
    targets = task["targets"]
    batch_size = max(1, min(int(task.get("batchSize") or len(targets)), len(targets)))
    retry_count = max(0, min(int(task.get("retryCount") or 0), 5))
    failure_policy = task.get("failurePolicy") or "STOP"
    deadline = time.monotonic() + TASK_TIMEOUT
    results = {}
    outputs = []
    canceled = False
    stopped = False
    with tempfile.TemporaryDirectory(prefix=f"autoops-job-{task['jobId']}-") as root:
        for batch_number, start in enumerate(range(0, len(targets), batch_size), start=1):
            batch = targets[start:start + batch_size]
            pending = list(batch)
            for attempt in range(retry_count + 1):
                attempt_dir = Path(root) / f"batch-{batch_number}-attempt-{attempt + 1}"
                attempt_dir.mkdir()
                code, canceled, output, batch_results = run_batch(
                    task, playbook, pending, str(attempt_dir), deadline
                )
                outputs.append(f"\n===== batch {batch_number} attempt {attempt + 1} =====\n{output}")
                results.update(batch_results)
                if canceled:
                    stopped = True
                    break
                failed_codes = {code for code, result in batch_results.items()
                                if result["status"] != "SUCCEEDED"}
                if not failed_codes:
                    break
                pending = [target for target in pending if target["assetCode"] in failed_codes]
            batch_failed = any(results[target["assetCode"]]["status"] != "SUCCEEDED" for target in batch)
            if canceled or (batch_failed and failure_policy == "STOP"):
                stopped = True
                break
        if stopped:
            for target in targets:
                results.setdefault(target["assetCode"], {
                    "assetCode": target["assetCode"], "status": "SKIPPED", "changed": False,
                    "summary": "not executed because the job was canceled or failure policy stopped later batches",
                })
    host_results = [results[target["assetCode"]] for target in targets]
    succeeded = all(result["status"] == "SUCCEEDED" for result in host_results)
    exit_code = 0 if succeeded else (143 if canceled else 2)
    return {"succeeded": succeeded, "canceled": canceled, "exitCode": exit_code,
            "outputExcerpt": "".join(outputs)[-MAX_OUTPUT:], "hostResults": host_results}


def main():
    if not RUNNER_ID.isdigit() or len(RUNNER_TOKEN) < 32:
        raise SystemExit("RUNNER_ID and RUNNER_TOKEN must be configured")
    while True:
        try:
            task = api("POST", "/api/runner-work/poll")
            if task is None:
                time.sleep(POLL_SECONDS)
                continue
            try:
                report = execute(task)
            except Exception as error:  # report infrastructure failures to the control plane
                report = {"succeeded": False, "canceled": False, "exitCode": 127,
                          "outputExcerpt": str(error)[:MAX_OUTPUT], "hostResults": []}
            api("POST", f"/api/runner-work/jobs/{task['jobId']}/report", report, task["leaseToken"])
        except KeyboardInterrupt:
            return
        except Exception as error:
            print(f"runner error: {error}", flush=True)
            time.sleep(POLL_SECONDS)


if __name__ == "__main__":
    main()
