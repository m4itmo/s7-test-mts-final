import argparse
import json
import os
import shutil
import socket
import subprocess
import time
import urllib.error
import urllib.request
import uuid
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path("/home/lol/study7/itmo-final-work/itmo-final/starter")
SCRATCH = Path(os.environ["TMPDIR"])


def now():
    return datetime.now(timezone.utc).isoformat()


def call(base, method, path, user, payload=None):
    headers = {
        "Authorization": f"Bearer student-{user}",
        "Content-Type": "application/json",
    }
    data = None if payload is None else json.dumps(payload, ensure_ascii=False).encode()
    request = urllib.request.Request(
        base + path, data=data, headers=headers, method=method
    )
    try:
        with urllib.request.urlopen(request, timeout=5) as response:
            return response.status, json.loads(response.read())
    except urllib.error.HTTPError as error:
        return error.code, json.loads(error.read())


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--cycles", type=int, default=9)
    parser.add_argument("--interval", type=float, default=15)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    if args.cycles < 1 or args.interval < 0:
        raise ValueError("invalid session parameters")
    args.output.mkdir(parents=True, exist_ok=True)
    work = SCRATCH / ("paced-shop-" + uuid.uuid4().hex)
    work.mkdir()
    shutil.copy(ROOT / "pom.xml", work / "pom.xml")
    shutil.copytree(ROOT / "src", work / "src")
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    base = f"http://127.0.0.1:{port}"
    env = os.environ.copy()
    env["JAVA_HOME"] = "/home/lol/.local/jdks/temurin-21"
    env["PATH"] = (
        env["JAVA_HOME"]
        + "/bin:/home/lol/.local/tools/apache-maven-3.9.12/bin:"
        + env["PATH"]
    )
    log = (args.output / "server.log").open("w", encoding="utf-8")
    server = subprocess.Popen(
        [
            "mvn",
            "-B",
            "-ntp",
            "compile",
            "exec:java",
            f"-Dapp.port={port}",
            "-Dexec.mainClass=ru.mts.itmo.finalwork.App",
        ],
        cwd=work,
        env=env,
        stdout=log,
        stderr=subprocess.STDOUT,
        start_new_session=True,
    )
    import signal

    try:
        for _ in range(60):
            if server.poll() is not None:
                raise RuntimeError(f"server exited {server.returncode}")
            try:
                with urllib.request.urlopen(
                    base + "/api/health", timeout=2
                ) as response:
                    if response.status == 200:
                        break
            except (OSError, urllib.error.URLError):
                time.sleep(1)
        else:
            raise RuntimeError("server did not become ready")
        started = time.monotonic()
        start_time = now()
        records = []
        previous_ids = set()
        with (args.output / "requests.jsonl").open("w", encoding="utf-8") as output:
            for i in range(args.cycles):
                quantity = i % 5 + 1
                title = f"Проверка {i + 1}"
                order_id = None
                for step in range(9):
                    if records:
                        time.sleep(args.interval)
                    moment = now()
                    if step == 0:
                        method, path, user, body, expected = (
                            "POST",
                            "/api/orders",
                            "alice",
                            {"title": title, "quantity": quantity},
                            201,
                        )
                    elif step == 1:
                        method, path, user, body, expected = (
                            "GET",
                            "/api/orders/" + order_id,
                            "alice",
                            None,
                            200,
                        )
                    elif step == 2:
                        method, path, user, body, expected = (
                            "GET",
                            "/api/orders/" + order_id,
                            "bob",
                            None,
                            403,
                        )
                    elif step == 3:
                        method, path, user, body, expected = (
                            "POST",
                            "/api/orders/" + order_id + "/cancel",
                            "alice",
                            None,
                            200,
                        )
                    elif step == 4:
                        method, path, user, body, expected = (
                            "POST",
                            "/api/orders/" + order_id + "/cancel",
                            "alice",
                            None,
                            409,
                        )
                    elif step == 5:
                        method, path, user, body, expected = (
                            "GET",
                            "/api/orders/" + order_id,
                            "alice",
                            None,
                            200,
                        )
                    elif step == 6:
                        method, path, user, body, expected = (
                            "POST",
                            "/api/orders",
                            "alice",
                            {"title": title, "quantity": 0},
                            400,
                        )
                    elif step == 7:
                        method, path, user, body, expected = (
                            "GET",
                            "/api/orders",
                            "alice",
                            None,
                            200,
                        )
                    else:
                        method, path, user, body, expected = (
                            "GET",
                            "/api/orders",
                            "bob",
                            None,
                            200,
                        )
                    status, payload = call(base, method, path, user, body)
                    if step == 0:
                        order_id = payload.get("id")
                        assert (
                            order_id
                        ), f"creation did not provide id: {status} {payload}"
                        previous_ids.add(order_id)
                    checks = {"status": status == expected}
                    if step == 0:
                        checks["created_fields"] = (
                            payload.get("status") == "NEW"
                            and payload.get("quantity") == quantity
                            and payload.get("totalRub")
                            == (1000 if quantity < 3 else 900) * quantity
                        )
                    elif step == 1:
                        checks["initial_state"] = (
                            payload.get("id") == order_id
                            and payload.get("status") == "NEW"
                        )
                    elif step == 2:
                        checks["no_order_fields"] = payload.get(
                            "code"
                        ) == "FORBIDDEN" and not any(
                            k in payload
                            for k in (
                                "id",
                                "owner",
                                "title",
                                "quantity",
                                "totalRub",
                                "status",
                            )
                        )
                    elif step in (3, 5):
                        checks["cancelled_state"] = (
                            payload.get("id") == order_id
                            and payload.get("status") == "CANCELLED"
                        )
                    elif step == 4:
                        checks["repeated_cancel"] = (
                            payload.get("code") == "ALREADY_CANCELLED"
                        )
                    elif step == 6:
                        checks["validation"] = payload.get("code") == "VALIDATION"
                    elif step == 7:
                        checks["owner_list"] = (
                            isinstance(payload, list)
                            and {x.get("id") for x in payload} == previous_ids
                            and all(
                                x.get("owner") == "alice"
                                and x.get("status") == "CANCELLED"
                                for x in payload
                            )
                        )
                    elif step == 8:
                        checks["other_owner_empty"] = payload == []
                    record = {
                        "time_utc": moment,
                        "cycle": i + 1,
                        "step": step + 1,
                        "method": method,
                        "path": path,
                        "user": user,
                        "request": body,
                        "status": status,
                        "expected_status": expected,
                        "checks": checks,
                        "response": payload,
                    }
                    records.append(record)
                    output.write(json.dumps(record, ensure_ascii=False) + "\n")
                    output.flush()
        elapsed = time.monotonic() - started
        summary = {
            "start_utc": start_time,
            "end_utc": now(),
            "elapsed_seconds": round(elapsed, 3),
            "interval_seconds": args.interval,
            "requests": len(records),
            "failed_requests": sum(not all(r["checks"].values()) for r in records),
            "description": "Paced automated HTTP checks on one process; waiting time is not active exploratory testing.",
        }
        (args.output / "summary.json").write_text(
            json.dumps(summary, indent=2, ensure_ascii=False) + "\n", encoding="utf-8"
        )
        print(json.dumps(summary, ensure_ascii=False), flush=True)
        if summary["failed_requests"]:
            raise SystemExit(1)
    finally:
        os.killpg(server.pid, signal.SIGTERM)
        try:
            server.wait(timeout=15)
        except subprocess.TimeoutExpired:
            os.killpg(server.pid, signal.SIGKILL)
            server.wait()
        log.close()
        shutil.rmtree(work)


if __name__ == "__main__":
    main()
