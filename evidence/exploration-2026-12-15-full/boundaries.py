import datetime, json, sys, urllib.request, urllib.error

base = "http://127.0.0.1:" + sys.argv[1]
out = open(sys.argv[2], "w", encoding="utf-8")


def go(label, data):
    req = urllib.request.Request(
        base + "/api/orders",
        data=data,
        method="POST",
        headers={
            "Authorization": "Bearer student-alice",
            "Content-Type": "application/json",
        },
    )
    try:
        with urllib.request.urlopen(req, timeout=10) as r:
            status = r.status
            body = r.read().decode()
    except urllib.error.HTTPError as e:
        status = e.code
        body = e.read().decode()
    record = {
        "time": datetime.datetime.now().astimezone().isoformat(timespec="milliseconds"),
        "case": label,
        "bytes": len(data),
        "status": status,
        "body": json.loads(body),
    }
    out.write(json.dumps(record, ensure_ascii=True) + "\n")
    print(label, len(data), status, record["body"].get("code", "created"))


prefix = b'{"title":"length test","quantity":1}'
for n in [16383, 16384, 16385]:
    go("valid JSON padded " + str(n), prefix + b" " * (n - len(prefix)))
for value in ["2147483647", "2147483648", "-2147483649", "1e0", "true", "null"]:
    go("quantity " + value, ('{"title":"x","quantity":' + value + "}").encode())
for title in ["\\u00a0", "\\u2003", "\\ud800"]:
    go("title literal " + title, ('{"title":"' + title + '","quantity":1}').encode())
out.close()
