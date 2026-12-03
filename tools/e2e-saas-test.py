# -*- coding: utf-8 -*-
"""SunYun SaaS 端到端联调脚本（UTF-8 安全）"""
import json
import subprocess
import sys
import time
import urllib.request

BASE = "http://127.0.0.1:8080"
REDIS_PWD = "br_dev_2026"


def http(method, path, body=None, token=None):
    req = urllib.request.Request(BASE + path, method=method)
    req.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    data = json.dumps(body, ensure_ascii=False).encode("utf-8") if body is not None else None
    with urllib.request.urlopen(req, data, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def captcha_code(tenant):
    cap = http("GET", "/captchaImage?tenant=" + tenant)
    uuid = cap["uuid"]
    key = "sy:{}:captcha_codes:{}".format(tenant, uuid)
    out = subprocess.run(
        ["docker", "exec", "sunyun-redis", "redis-cli", "-a", REDIS_PWD, "--no-auth-warning", "GET", key],
        capture_output=True, text=True).stdout.strip()
    return uuid, out.strip('"')


def main():
    # 0. 等后端就绪
    for _ in range(60):
        try:
            http("GET", "/captchaImage?tenant=platform")
            break
        except Exception:
            time.sleep(3)
    else:
        sys.exit("后端未就绪")

    # 1. 平台登录
    uuid, code = captcha_code("platform")
    login = http("POST", "/login", {"tenantCode": "platform", "username": "platform_admin",
                                    "password": "admin123", "code": code, "uuid": uuid})
    assert login.get("token"), login
    token = login["token"]
    print("[1] 平台登录 OK")

    # 2. 用 UTF-8 修正 demo1 企业名
    upd = http("PUT", "/platform/tenant", {
        "tenantId": 1, "tenantName": "演示企业一号", "status": "0", "maxUsers": 10
    }, token)
    print("[2] 更正企业名:", upd.get("code"))

    # 3. 租户登录
    uuid, code = captcha_code("demo1")
    tlogin = http("POST", "/login", {"tenantCode": "demo1", "username": "admin",
                                     "password": "SxG#LekHZ58V", "code": code, "uuid": uuid})
    assert tlogin.get("token"), tlogin
    ttoken = tlogin["token"]
    print("[3] 租户 admin 登录 OK")

    # 4. 租户 getInfo
    info = http("GET", "/getInfo", token=ttoken)
    print("[4] getInfo:", info.get("user", {}).get("userName"),
          "roles:", info.get("roles"), "tenant:", info.get("tenantCode"))

    # 5. 租户路由
    routers = http("GET", "/getRouters", token=ttoken)
    print("[5] getRouters:", routers.get("code"), "菜单组数:", len(routers.get("data") or []))

    # 6. 平台侧确认租户名与客户端配置
    tenants = http("GET", "/platform/tenant/list", token=token)
    names = {t["tenantCode"]: t["tenantName"] for t in tenants.get("data") or []}
    print("[6] 租户列表:", names)
    clients = http("GET", "/platform/client/list", token=token)
    cl = (clients.get("data") or [{}])[0]
    print("[7] 海关客户端:", cl.get("tenantCode"), cl.get("mirrorDbName"), cl.get("mirrorDbUser"),
          "隧道状态:", cl.get("tunnelStatus"))

    print("E2E ALL PASS")


if __name__ == "__main__":
    main()
