import urllib.request, urllib.error, json, datetime, uuid

base = "http://127.0.0.1:18761"


def req(label, method, path, body=None, token="student-alice"):
    data = (
        None
        if body is None
        else (
            body
            if isinstance(body, bytes)
            else json.dumps(body, ensure_ascii=False).encode()
        )
    )
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    try:
        with urllib.request.urlopen(
            urllib.request.Request(
                base + path, data=data, headers=headers, method=method
            ),
            timeout=5,
        ) as r:
            status = r.status
            payload = r.read().decode()
    except urllib.error.HTTPError as e:
        status = e.code
        payload = e.read().decode()
    print(
        json.dumps(
            {
                "time": datetime.datetime.now(datetime.timezone.utc).isoformat(),
                "case": label,
                "method": method,
                "path": path,
                "body": (
                    body.decode(errors="replace")
                    if isinstance(body, bytes) and len(body) < 100
                    else body if not isinstance(body, bytes) else f"<{len(body)} bytes>"
                ),
                "token": token,
                "status": status,
                "response": json.loads(payload),
            },
            ensure_ascii=False,
        ),
        flush=True,
    )
    return status, json.loads(payload)


req("без токена", "GET", "/api/orders", token=None)
req("неизвестный токен", "GET", "/api/orders", token="wrong")
for q in [0, 1, 2, 3, 4, 5, 6, 1.5, "1", None]:
    req("граница quantity", "POST", "/api/orders", {"title": "Граница", "quantity": q})
for title in ["", "   ", "x" * 80, "x" * 81, "😀" * 50]:
    req("граница title", "POST", "/api/orders", {"title": title, "quantity": 1})
req("битый JSON", "POST", "/api/orders", b"{")
req("тело > 16 KiB", "POST", "/api/orders", b" " * 16385)
_, order = req(
    "чужой заказ: подготовка",
    "POST",
    "/api/orders",
    {"title": "Личный заказ", "quantity": 1},
)
p = "/api/orders/" + order["id"]
req("чужой GET", "GET", p, token="student-bob")
req("чужая отмена", "POST", p + "/cancel", token="student-bob")
req("после чужой отмены", "GET", p)
req("отмена владельцем", "POST", p + "/cancel")
req("повтор отмены", "POST", p + "/cancel")
req("отсутствующий заказ", "GET", "/api/orders/" + str(uuid.uuid4()))
req("недопустимый метод", "PUT", "/api/orders")
req("чужой список", "GET", "/api/orders", token="student-bob")
