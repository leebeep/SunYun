# -*- coding: utf-8 -*-
"""补拍含预录入编号的截图，拍前在页面 DOM 内做脱敏（与旧手册展示一致）。
用法: python reshoot_masked.py <admin|entadmin>
"""
import sys, time, pathlib
from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(r"D:\Filez\app\development\SunYun")
WORK = ROOT / "tools" / "manual-shots"
IMGDIR = ROOT / "docs" / "manual" / "images"
ANSWER = WORK / "answer.txt"
PROGRESS = WORK / "progress.txt"
CHROME = r"C:\Users\techj\AppData\Local\ms-playwright\chromium-1255\chrome-win64\chrome.exe"

phase = sys.argv[1] if len(sys.argv) > 1 else "admin"

MASK_JS = """
() => {
  const re = /(EPD|PTO2|SDO2|RRD2|MSO2)-([A-Z0-9]{4})[A-Z0-9]*([A-Z0-9]{4})/g;
  const walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  let n;
  const hits = [];
  while ((n = walk.nextNode())) {
    const v = n.nodeValue;
    if (v && v.indexOf('-') !== -1 && /[A-Z0-9]{8,}/.test(v)) {
      const nv = v.replace(re, '$1-$2****$3');
      if (nv !== v) { n.nodeValue = nv; hits.push(1); }
    }
  }
  return hits.length;
}
"""

def log(msg):
    with open(PROGRESS, "a", encoding="utf-8") as f:
        f.write(f"[{time.strftime('%H:%M:%S')}] {msg}\n")

def shot(page, name, wait_ms=600):
    masked = page.evaluate(MASK_JS)
    page.wait_for_timeout(wait_ms)
    page.screenshot(path=str(IMGDIR / f"{name}.png"))
    log(f"shot {name} (masked {masked})")

def dismiss_security(page):
    """关闭登录后的'安全提示'等模态框"""
    for _ in range(2):
        box = page.locator(".el-overlay-message-box")
        if box.count() and box.first.is_visible():
            btns = page.locator(".el-overlay-message-box button")
            if btns.count():
                try:
                    page.locator(".el-overlay-message-box").get_by_role("button", name="确 定").first.click(timeout=1500)
                except Exception:
                    btns.last.click()
                page.wait_for_timeout(400)
        else:
            break

def login(page, ent, user):
    page.goto("http://localhost/login", wait_until="domcontentloaded")
    page.wait_for_selector("input[placeholder='账号']")
    page.fill("input[placeholder^='企业编码']", ent)
    page.fill("input[placeholder='账号']", user)
    page.fill("input[placeholder='密码']", "admin123")
    if page.locator("input[placeholder='验证码']").count():
        page.wait_for_selector("img.login-code-img", timeout=10000)
        page.locator("img.login-code-img").first.screenshot(path=str(WORK / "captcha.png"))
        ANSWER.write_text("", encoding="utf-8")
        log(f"WAIT_CAPTCHA {ent}/{user}")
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
    page.wait_for_timeout(1000)
    dismiss_security(page)
    log("LOGIN_OK")

def goto(page, url, text=None):
    page.goto(f"http://localhost{url}", wait_until="domcontentloaded")
    page.wait_for_timeout(400)
    if text:
        page.wait_for_selector(f"text={text}", timeout=15000)

def main():
    with sync_playwright() as p:
        browser = p.chromium.launch(headless=True, executable_path=CHROME)
        ctx = browser.new_context(viewport={"width": 1680, "height": 1050}, device_scale_factor=2, locale="zh-CN")
        page = ctx.new_page()
        login(page, "hntf", "entadmin" if phase == "entadmin" else "admin")

        if phase == "admin":
            # 01c 物料详情
            goto(page, "/bonded/material-detail/index/1", "物料清单详情")
            shot(page, "01c-物料详情")
            # 03 入库单详情
            goto(page, "/bonded/inbound-detail/index/1", "入库单详情")
            shot(page, "03-入库单详情")
            # 05b 发料单详情
            goto(page, "/bonded/issue-detail/index/1", "发料单详情")
            shot(page, "05b-发料单详情")
            # 06b 收料单详情
            goto(page, "/bonded/receive-detail/index/1", "收料单详情")
            shot(page, "06b-收料单详情")
            # 07b 出库单详情
            goto(page, "/bonded/outbound-detail/index/1", "出库单详情")
            shot(page, "07b-出库单详情")
            # 08 联网日志列表
            goto(page, "/bonded/declare", "IN20261129001")
            shot(page, "08-申报看板-日志")
            # 09 回执详情弹窗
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
        else:
            # 00b 用户管理
            goto(page, "/system/user", "用户昵称")
            shot(page, "00b-用户管理")
            # 00c 新增用户弹窗
            page.get_by_role("button", name="新增").first.click()
            page.wait_for_selector("text=添加用户", timeout=15000)
            shot(page, "00c-新增用户", 900)

        browser.close()
    log("DONE")

if __name__ == "__main__":
    main()
