import concurrent.futures, datetime, json, urllib.request, urllib.error, sys, threading

base = "http://127.0.0.1:" + sys.argv[1]
out = open(sys.argv[2], "a", encoding="utf-8")
lock = threading.Lock()


def call(label, method, path, body=None, token="student-alice"):
    data = (
        None
        if body is None
        else (
            body
            if isinstance(body, bytes)
            else json.dumps(body, ensure_ascii=False).encode()
        )
    )
    h = {"Content-Type": "application/json"}
    if token is not None:
        h["Authorization"] = "Bearer " + token
    req = urllib.request.Request(base + path, data=data, headers=h, method=method)
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            status = r.status
            raw = r.read().decode()
    except urllib.error.HTTPError as e:
        status = e.code
        raw = e.read().decode()
    except Exception as e:
        status = None
        raw = repr(e)
    try:
        result = json.loads(raw)
    except:
        result = raw
    record = {
        "time": datetime.datetime.now().astimezone().isoformat(timespec="milliseconds"),
        "case": label,
        "method": method,
        "path": path,
        "status": status,
        "response": result,
    }
    with lock:
        out.write(json.dumps(record, ensure_ascii=False) + "\n")
        out.flush()
    return status, result


for token in [None, "garbage", "student-bob"]:
    call("authentication", "GET", "/api/orders", token=token)
s, o = call(
    "create alice concurrency target",
    "POST",
    "/api/orders",
    {"title": "concurrent target", "quantity": 3},
)
oid = o["id"]
for m, p in [("GET", f"/api/orders/{oid}"), ("POST", f"/api/orders/{oid}/cancel")]:
    call("bob cannot access alice", m, p, token="student-bob")
call("alice remains NEW", "GET", f"/api/orders/{oid}")
with concurrent.futures.ThreadPoolExecutor(max_workers=12) as ex:
    list(
        ex.map(
            lambda i: call(
                "concurrent cancel " + str(i), "POST", f"/api/orders/{oid}/cancel"
            ),
            range(12),
        )
    )
call("state after concurrent cancellation", "GET", f"/api/orders/{oid}")
for name, title, q in [
    ("q0", "x", 0),
    ("q6", "x", 6),
    ("qfraction", "x", 1.5),
    ("qstr", "x", "1"),
    ("qnull", "x", None),
    ("empty", "   ", 1),
    ("80ascii", "x" * 80, 1),
    ("81ascii", "x" * 81, 1),
    ("40emoji", "😀" * 40, 1),
    ("41emoji", "😀" * 41, 1),
    ("html", "<img src=x onerror=alert(1)>", 1),
]:
    call("boundary " + name, "POST", "/api/orders", {"title": title, "quantity": q})
for name, body in [
    ("empty", b""),
    ("trailing", b'{"title":"x","quantity":1} {}'),
    ("16KiB", b" " * 16384),
    ("16KiB+1", b" " * 16385),
]:
    call("body " + name, "POST", "/api/orders", body)
call("invalid UUID", "GET", "/api/orders/not-a-uuid")
call("unmatched route", "GET", "/api/orders/abc/xyz")
call("method not allowed", "PUT", "/api/orders")
call("final alice list", "GET", "/api/orders")
call("final bob list", "GET", "/api/orders", token="student-bob")
out.close()
