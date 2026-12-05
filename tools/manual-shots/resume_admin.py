# -*- coding: utf-8 -*-
"""续拍 admin 阶段剩余截图：09/10/11/11b/12"""
import sys, time, pathlib
from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(r"D:\Filez\app\development\SunYun")
WORK = ROOT / "tools" / "manual-shots"
IMGDIR = ROOT / "docs" / "manual" / "images"
ANSWER = WORK / "answer.txt"
PROGRESS = WORK / "progress.txt"

def log(msg):
    with open(PROGRESS, "a", encoding="utf-8") as f:
        f.write(f"[{time.strftime('%H:%M:%S')}] {msg}\n")

def shot(page, name, wait_ms=600):
    page.wait_for_timeout(wait_ms)
    page.screenshot(path=str(IMGDIR / f"{name}.png"))
    log(f"shot {name}")

def login(page):
    page.goto("http://localhost/login", wait_until="domcontentloaded")
    page.wait_for_selector("input[placeholder='账号']")
    page.fill("input[placeholder^='企业编码']", "hntf")
    page.fill("input[placeholder='账号']", "admin")
    page.fill("input[placeholder='密码']", "admin123")
    if page.locator("input[placeholder='验证码']").count():
        page.wait_for_selector("img.login-code-img", timeout=10000)
        page.locator("img.login-code-img").first.screenshot(path=str(WORK / "captcha.png"))
        ANSWER.write_text("", encoding="utf-8")
        log("WAIT_CAPTCHA hntf/admin")
        deadline = time.time() + 240
        code = ""
        while time.time() < deadline:
            code = ANSWER.read_text(encoding="utf-8").strip()
            if code:
                break
            time.sleep(0.5)
        page.fill("input[placeholder='验证码']", code)
    page.locator("button", has_text="登").first.click()
    page.wait_for_url("**/index", timeout=15000)
    page.wait_for_timeout(1200)
    log("LOGIN_OK")

def main():
    with sync_playwright() as p:
        browser = p.chromium.launch(
            headless=True,
            executable_path=r"C:\Users\techj\AppData\Local\ms-playwright\chromium-1255\chrome-win64\chrome.exe",
        )
        ctx = browser.new_context(viewport={"width": 1680, "height": 1050}, device_scale_factor=2, locale="zh-CN")
        page = ctx.new_page()
        login(page)

        # 08 联网日志（可能已拍，跳过）——直接 09 回执详情弹窗
        page.goto("http://localhost/bonded/declare", wait_until="domcontentloaded")
        page.wait_for_selector("text=IN20261129001", timeout=15000)
        page.wait_for_timeout(400)
        row = page.locator("tr", has_text="IN20261129001").first
        row.get_by_text("回执详情").click()
        page.wait_for_selector("text=申报过程", timeout=15000)
        shot(page, "09-回执详情弹窗", 900)
        page.get_by_role("button", name="关 闭").first.click()
        page.wait_for_timeout(400)

        # 10 统计概览
        page.get_by_text("统计概览").first.click()
        page.wait_for_timeout(900)
        shot(page, "10-申报看板-统计")

        # 11 库存台账 / 11b 流水
        page.goto("http://localhost/bonded/stock", wait_until="domcontentloaded")
        page.wait_for_selector("text=PBT-MOD01", timeout=15000)
        page.wait_for_timeout(400)
        shot(page, "11-库存台账")
        page.goto("http://localhost/bonded/stockDetail?materialId=1", wait_until="domcontentloaded")
        page.wait_for_selector("text=PBT-MOD01", timeout=15000)
        page.wait_for_timeout(400)
        shot(page, "11b-库存台账流水")

        # 12 参数设置
        page.goto("http://localhost/system/config", wait_until="domcontentloaded")
        page.wait_for_selector("text=企业海关编号", timeout=15000)
        shot(page, "12-参数设置")

        browser.close()
    log("DONE")

if __name__ == "__main__":
    main()
