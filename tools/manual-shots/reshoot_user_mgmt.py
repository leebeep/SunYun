# -*- coding: utf-8 -*-
"""补拍 00b/00c：登录后耐心关掉延迟弹出的"安全提示"，再截图"""
import time, pathlib
from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(r"D:\Filez\app\development\SunYun")
WORK = ROOT / "tools" / "manual-shots"
IMGDIR = ROOT / "docs" / "manual" / "images"
ANSWER = WORK / "answer.txt"
PROGRESS = WORK / "progress.txt"
CHROME = r"C:\Users\techj\AppData\Local\ms-playwright\chromium-1255\chrome-win64\chrome.exe"

def log(msg):
    with open(PROGRESS, "a", encoding="utf-8") as f:
        f.write(f"[{time.strftime('%H:%M:%S')}] {msg}\n")

def dialog_visible(page):
    try:
        return page.locator(".el-overlay-message-box:visible").count() > 0
    except Exception:
        return False

def dismiss_dialog(page):
    """点'取消'关闭安全提示弹窗；返回是否关了一个"""
    closed = False
    for _ in range(3):
        if dialog_visible(page):
            try:
                page.locator(".el-overlay-message-box:visible").get_by_role("button", name="取消").first.click(timeout=1500)
                closed = True
                page.wait_for_timeout(400)
            except Exception:
                break
        else:
            break
    return closed

def wait_dialog_settled(page, settle_s=6):
    """等安全提示出现并关掉（它登录后延迟 2~4 秒弹出）"""
    deadline = time.time() + settle_s
    while time.time() < deadline:
        if dialog_visible(page):
            dismiss_dialog(page)
        page.wait_for_timeout(500)
    # 最后确认没有弹窗
    assert not dialog_visible(page), "安全提示弹窗未能关闭"

def shot(page, name, wait_ms=600):
    page.wait_for_timeout(wait_ms)
    page.screenshot(path=str(IMGDIR / f"{name}.png"))
    log(f"shot {name}")

def main():
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True, executable_path=CHROME)
        ctx = browser.new_context(viewport={"width": 1680, "height": 1050}, device_scale_factor=2, locale="zh-CN")
        page = ctx.new_page()
        page.goto("http://localhost/login", wait_until="domcontentloaded")
        page.wait_for_selector("input[placeholder='账号']")
        page.fill("input[placeholder^='企业编码']", "hntf")
        page.fill("input[placeholder='账号']", "entadmin")
        page.fill("input[placeholder='密码']", "admin123")
        if page.locator("input[placeholder='验证码']").count():
            page.wait_for_selector("img.login-code-img", timeout=10000)
            page.locator("img.login-code-img").first.screenshot(path=str(WORK / "captcha.png"))
            ANSWER.write_text("", encoding="utf-8")
            log("WAIT_CAPTCHA hntf/entadmin")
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
        log("LOGIN_OK")
        wait_dialog_settled(page)

        # 00b 用户管理
        page.goto("http://localhost/system/user", wait_until="domcontentloaded")
        page.wait_for_selector("text=用户昵称", timeout=15000)
        page.wait_for_timeout(1500)  # 弹窗可能延迟出现
        wait_dialog_settled(page, 3)
        page.wait_for_selector("text=entadmin", timeout=10000)
        shot(page, "00b-用户管理")

        # 00c 新增用户弹窗
        clicked = False
        for i in range(4):
            if dialog_visible(page):
                dismiss_dialog(page)
            try:
                page.get_by_role("button", name="新增").first.click(timeout=2000)
                clicked = True
            except Exception:
                continue
            page.wait_for_timeout(600)
            if page.get_by_text("添加用户").count():
                break
            clicked = False
        assert clicked and page.get_by_text("添加用户").count(), "添加用户弹窗未打开"
        wait_dialog_settled(page, 2)
        shot(page, "00c-新增用户", 700)

        browser.close()
    log("DONE")

if __name__ == "__main__":
    main()
