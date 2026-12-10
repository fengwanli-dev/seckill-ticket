# -*- coding: utf-8 -*-
"""下单接口压测：并发发起 N 个下单请求，统计成功/失败/耗时。

用法：
    python loadtest.py --ticket 900 --n 200 --concurrency 50
"""
import argparse
import json
import random
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor


def one(base, ticket_id):
    body = json.dumps({
        "userId": random.randint(1, 5),
        "ticketId": ticket_id,
        "quantity": 1,
    }).encode("utf-8")
    req = urllib.request.Request(
        base + "/api/orders", data=body, method="POST",
        headers={"Content-Type": "application/json"})
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            payload = json.loads(r.read().decode("utf-8"))
            return payload.get("code")
    except urllib.error.HTTPError as e:
        try:
            return json.loads(e.read().decode("utf-8")).get("code")
        except Exception:
            return "HTTP%d" % e.code
    except Exception as e:
        return type(e).__name__


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://127.0.0.1:8080")
    ap.add_argument("--ticket", type=int, required=True)
    ap.add_argument("--n", type=int, default=200)
    ap.add_argument("--concurrency", type=int, default=50)
    args = ap.parse_args()

    started = time.time()
    with ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        results = list(pool.map(lambda _: one(args.base, args.ticket), range(args.n)))
    cost = time.time() - started

    summary = {}
    for r in results:
        summary[r] = summary.get(r, 0) + 1

    print("总请求      : %d" % args.n)
    print("并发度      : %d" % args.concurrency)
    print("总耗时      : %.2f s" % cost)
    print("QPS         : %.1f" % (args.n / cost if cost else 0))
    print("结果分布    : %s" % json.dumps(summary, ensure_ascii=False))
    print("成功下单数  : %d" % summary.get(0, 0))


if __name__ == "__main__":
    main()