import json, time, urllib.request, urllib.error, uuid
from datetime import datetime, timezone

start = time.monotonic()
print("start_utc=" + datetime.now(timezone.utc).isoformat())
base = "http://127.0.0.1:8080"


def req(method, path, token=None, body=None):
    h = {}
    data = None
    if token:
        h["Authorization"] = "Bearer " + token
    if body is not None:
        data = body.encode()
        h["Content-Type"] = "application/json"
    try:
        with urllib.request.urlopen(
            urllib.request.Request(base + path, data=data, headers=h, method=method),
            timeout=4,
        ) as r:
            return r.status, json.loads(r.read())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read())


def show(label, check, expected):
    print(
        label,
        "PASS" if check == expected else "FAIL",
        "actual=",
        json.dumps(check, ensure_ascii=False),
        "expected=",
        json.dumps(expected, ensure_ascii=False),
    )


a = "student-alice"
b = "student-bob"
for label, body in [
    ("empty", ""),
    ("malformed", "{"),
    ("float", '{"title":"A","quantity":1.5}'),
    ("string", '{"title":"A","quantity":"1"}'),
    ("null", '{"title":"A","quantity":null}'),
    ("quantity0", '{"title":"A","quantity":0}'),
    ("quantity6", '{"title":"A","quantity":6}'),
    ("blank", '{"title":"   ","quantity":1}'),
    ("title81", json.dumps({"title": "A" * 81, "quantity": 1})),
]:
    status, payload = req("POST", "/api/orders", a, body)
    show(label, [status, payload.get("code")], [400, "VALIDATION"])
for n in [1, 2, 3, 4, 5]:
    status, p = req(
        "POST",
        "/api/orders",
        a,
        json.dumps({"title": "Explore-" + str(n), "quantity": n}),
    )
    show(
        "quantity" + str(n),
        [status, p.get("totalRub")],
        [201, n * 1000 if n < 3 else n * 900],
    )
status, p = req(
    "POST", "/api/orders", a, json.dumps({"title": "Explore-private", "quantity": 1})
)
oid = p["id"]
for label, method, path, token, expected in [
    ("no-token", "GET", "/api/orders", None, [401, "UNAUTHORIZED"]),
    ("unknown-token", "GET", "/api/orders", "invalid", [401, "UNAUTHORIZED"]),
    ("foreign-read", "GET", "/api/orders/" + oid, b, [403, "FORBIDDEN"]),
    ("foreign-cancel", "POST", "/api/orders/" + oid + "/cancel", b, [403, "FORBIDDEN"]),
    ("missing", "GET", "/api/orders/" + str(uuid.uuid4()), a, [404, "NOT_FOUND"]),
]:
    s, p = req(method, path, token)
    show(label, [s, p.get("code")], expected)
s, p = req("GET", "/api/orders/" + oid, a)
show("foreign-cancel-no-change", [s, p.get("status")], [200, "NEW"])
s, p = req("POST", "/api/orders/" + oid + "/cancel", a)
show("owner-cancel", [s, p.get("status")], [200, "CANCELLED"])
s, p = req("POST", "/api/orders/" + oid + "/cancel", a)
show("repeat-cancel", [s, p.get("code")], [409, "ALREADY_CANCELLED"])
s, p = req("GET", "/api/orders", b)
show("bob-list-isolated", [s, len(p)], [200, 0])
print("end_utc=" + datetime.now(timezone.utc).isoformat())
print("elapsed_seconds=%.3f" % (time.monotonic() - start))
