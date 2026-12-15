import collections, concurrent.futures, datetime, json, sys, threading, urllib.request, urllib.error, uuid

base = "http://127.0.0.1:" + sys.argv[1]
output = sys.argv[2]
group = "batch-" + str(uuid.uuid4())
gate = threading.Barrier(20)


def req(method, path, token, body=None):
    data = None if body is None else json.dumps(body).encode()
    r = urllib.request.Request(
        base + path,
        data=data,
        method=method,
        headers={
            "Authorization": "Bearer student-" + token,
            "Content-Type": "application/json",
        },
    )
    try:
        with urllib.request.urlopen(r, timeout=15) as x:
            return x.status, json.loads(x.read())
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read())
    except Exception as e:
        return None, str(e)


def task(i):
    owner = "alice" if i % 2 == 0 else "bob"
    gate.wait()
    status, body = req(
        "POST",
        "/api/orders",
        owner,
        {"title": group + "-" + str(i), "quantity": (i % 5) + 1},
    )
    return {"index": i, "owner": owner, "status": status, "body": body}


start = datetime.datetime.now().astimezone().isoformat(timespec="milliseconds")
with concurrent.futures.ThreadPoolExecutor(max_workers=20) as pool:
    results = list(pool.map(task, range(20)))
lists = {owner: req("GET", "/api/orders", owner) for owner in ("alice", "bob")}
summary = {
    "start": start,
    "end": datetime.datetime.now().astimezone().isoformat(timespec="milliseconds"),
    "batch": group,
    "results": results,
    "lists": lists,
}
with open(output, "w", encoding="utf-8") as f:
    json.dump(summary, f, ensure_ascii=False, indent=2)
for owner, (status, orders) in lists.items():
    batch = [o for o in orders if o["title"].startswith(group)] if status == 200 else []
    print(
        owner,
        "list status",
        status,
        "batch count",
        len(batch),
        "owners",
        collections.Counter(o["owner"] for o in batch),
    )
print(
    "create statuses",
    collections.Counter(r["status"] for r in results),
    "unique ids",
    len({r["body"]["id"] for r in results if r["status"] == 201}),
)
