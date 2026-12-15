import urllib.request, urllib.error, json, datetime

base = "http://127.0.0.1:18761"


def call(method, path, raw=None):
    h = {"Authorization": "Bearer student-bob", "Content-Type": "application/json"}
    try:
        with urllib.request.urlopen(
            urllib.request.Request(base + path, data=raw, headers=h, method=method),
            timeout=5,
        ) as r:
            s = r.status
            v = json.loads(r.read())
    except urllib.error.HTTPError as e:
        s = e.code
        v = json.loads(e.read())
    return s, v


def record(case, data):
    print(
        json.dumps(
            {
                "time": datetime.datetime.now(datetime.timezone.utc).isoformat(),
                "case": case,
                **data,
            },
            ensure_ascii=False,
        ),
        flush=True,
    )


def create(title, q=1):
    return json.dumps({"title": title, "quantity": q}, ensure_ascii=False).encode()


before = call("GET", "/api/orders")[1]
s, v = call("POST", "/api/orders", create("   "))
after = call("GET", "/api/orders")[1]
record(
    "invalid no insert",
    {
        "before": len(before),
        "status": s,
        "response": v,
        "after": len(after),
        "same_ids": {x["id"] for x in before} == {x["id"] for x in after},
    },
)
for title in ["  Книга  ", "😀" * 40, "😀" * 41]:
    s, v = call("POST", "/api/orders", create(title))
    record(
        "unicode or strip",
        {"input": title, "codepoints": len(title), "status": s, "response": v},
    )
for raw in [b"", b"{}", b'{"title":"x","quantity":1} {}']:
    s, v = call("POST", "/api/orders", raw)
    record("invalid body", {"input": raw.decode(), "status": s, "response": v})
