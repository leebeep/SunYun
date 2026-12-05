# -*- coding: utf-8 -*-
"""重拍企业-系统使用SOP的手册截图（替换旧犀牛logo截图）。
用法: python capture_manual.py <admin|entadmin>
验证码采用"停-答"机制：脚本截图验证码到 captcha.png 后轮询 answer.txt，
由外部( agent )读取图片计算后写入答案。
"""
import sys, time, pathlib
from playwright.sync_api import sync_playwright

ROOT = pathlib.Path(r"D:\Filez\app\development\SunYun")
WORK = ROOT / "tools" / "manual-shots"
IMGDIR = ROOT / "docs" / "manual" / "images"
WORK.mkdir(parents=True, exist_ok=True)
IMGDIR.mkdir(parents=True, exist_ok=True)
CAPTCHA = WORK / "captcha.png"
ANSWER = WORK / "answer.txt"
PROGRESS = WORK / "progress.txt"

phase = sys.argv[1] if len(sys.argv) > 1 else "admin"
ACCOUNT = {
    "admin": ("hntf", "admin", "admin123"),
    "entadmin": ("hntf", "entadmin", "admin123"),
}[phase]

def log(msg):
    with open(PROGRESS, "a", encoding="utf-8") as f:
        f.write(f"[{time.strftime('%H:%M:%S')}] {msg}\n")

def shot(page, name, wait_ms=600):
    page.wait_for_timeout(wait_ms)
    page.screenshot(path=str(IMGDIR / f"{name}.png"))
    log(f"shot {name}")

def wait_text(page, text, timeout=15000):
    page.wait_for_selector(f"text={text}", timeout=timeout)

def goto(page, url, wait_text_=None):
    page.goto(f"http://localhost{url}", wait_until="domcontentloaded")
    page.wait_for_timeout(400)
    if wait_text_:
        wait_text(page, wait_text_)

def login(page):
    page.goto("http://localhost/login", wait_until="domcontentloaded")
    page.wait_for_selector("input[placeholder='账号']")
    page.fill("input[placeholder^='企业编码']", ACCOUNT[0])
    page.fill("input[placeholder='账号']", ACCOUNT[1])
    page.fill("input[placeholder='密码']", ACCOUNT[2])
    # hntf 租户验证码已关闭；若页面上出现验证码输入框则等待外部答案（兜底）
    has_code = page.locator("input[placeholder='验证码']").count()
    if has_code:
        page.wait_for_selector("img.login-code-img", timeout=10000)
        page.locator("img.login-code-img").first.screenshot(path=str(CAPTCHA))
        ANSWER.write_text("", encoding="utf-8")
        log(f"WAIT_CAPTCHA {ACCOUNT[0]}/{ACCOUNT[1]}")
        deadline = time.time() + 240
        code = ""
        while time.time() < deadline:
            code = ANSWER.read_text(encoding="utf-8").strip()
            if code:
                break
            time.sleep(0.5)
        if not code:
            raise RuntimeError("captcha answer timeout")
        page.fill("input[placeholder='验证码']", code)
    page.locator("button", has_text="登").first.click()
    page.wait_for_url("**/index", timeout=15000)
    page.wait_for_timeout(1200)
    log("LOGIN_OK")

def el_select_set(page, label, option_text):
    """Element Plus 下拉：点开 label 所在表单项的 select，再选选项"""
    page.locator(f".el-form-item:has-text('{label}') .el-select").first.click()
    page.wait_for_timeout(300)
    page.locator(f".el-select-dropdown:visible .el-select-dropdown__item:has-text('{option_text}')").first.click()
    page.wait_for_timeout(300)

def main():
    PROGRESS.write_text("", encoding="utf-8")
    with sync_playwright() as p:
        browser = p.chromium.launch(
            headless=True,
            executable_path=r"C:\Users\techj\AppData\Local\ms-playwright\chromium-1255\chrome-win64\chrome.exe",
        )
        ctx = browser.new_context(
            viewport={"width": 1680, "height": 1050},
            device_scale_factor=2,
            locale="zh-CN",
        )
        page = ctx.new_page()
        login(page)

        if phase == "admin":
            # 00 首页
            goto(page, "/index", None)
            wait_text(page, "业务流程")
            shot(page, "00-首页", 900)

            # 01 物料清单
            goto(page, "/bonded/material", None)
            wait_text(page, "PBT-MOD01")
            shot(page, "01-物料清单")

            # 01c 物料详情（PBT-MOD01 id=1）
            goto(page, "/bonded/material-detail/index/1", None)
            wait_text(page, "物料清单详情")
            shot(page, "01c-物料详情")

            # 01b 备案在途（筛选海关状态=已同步镜像）
            goto(page, "/bonded/material", None)
            wait_text(page, "PBT-MOD01")
            el_select_set(page, "海关状态", "已同步镜像")
            page.get_by_role("button", name="搜索").click()
            wait_text(page, "WL202611290001")
            shot(page, "01b-物料-备案在途")

            # 02 入库清单 / 03 详情
            goto(page, "/bonded/inbound", None)
            wait_text(page, "IN20261129001")
            shot(page, "02-入库清单")
            goto(page, "/bonded/inbound-detail/index/1", None)
            wait_text(page, "入库单详情")
            shot(page, "03-入库单详情")

            # 04 工单 / 04b 详情
            goto(page, "/bonded/workorder", None)
            wait_text(page, "WO20261129001")
            shot(page, "04-工单")
            goto(page, "/bonded/workorder-detail/index/1", None)
            wait_text(page, "维修工单详情")
            shot(page, "04b-工单详情")

            # 05 发料 / 05b 详情
            goto(page, "/bonded/issue", None)
            wait_text(page, "IS20261129001")
            shot(page, "05-发料单")
            goto(page, "/bonded/issue-detail/index/1", None)
            wait_text(page, "发料单详情")
            shot(page, "05b-发料单详情")

            # 06 收料 / 06b 详情
            goto(page, "/bonded/receive", None)
            wait_text(page, "RC20261129001")
            shot(page, "06-收料单")
            goto(page, "/bonded/receive-detail/index/1", None)
            wait_text(page, "收料单详情")
            shot(page, "06b-收料单详情")

            # 07 出库 / 07b 详情
            goto(page, "/bonded/outbound", None)
            wait_text(page, "OUT20261129001")
            shot(page, "07-出库清单")
            goto(page, "/bonded/outbound-detail/index/1", None)
            wait_text(page, "出库单详情")
            shot(page, "07b-出库单详情")

            # 08 联网日志
            goto(page, "/bonded/declare", None)
            wait_text(page, "IN20261129001")
            shot(page, "08-申报看板-日志")

            # 09 回执详情弹窗（入库单行）
            row = page.locator("tr", has_text="IN20261129001").first
            row.get_by_text("回执详情").click()
            wait_text(page, "海关回执")
            shot(page, "09-回执详情弹窗", 900)
            page.get_by_role("button", name="关 闭").first.click()
            page.wait_for_timeout(300)

            # 10 统计概览
            page.get_by_text("统计概览").first.click()
            wait_text(page, "统计概览")
            shot(page, "10-申报看板-统计", 900)

            # 11 库存台账 / 11b 流水
            goto(page, "/bonded/stock", None)
            wait_text(page, "PBT-MOD01")
            shot(page, "11-库存台账")
            goto(page, "/bonded/stockDetail?materialId=1", None)
            wait_text(page, "PBT-MOD01")
            shot(page, "11b-库存台账流水")

            # 12 参数设置
            goto(page, "/system/config", None)
            wait_text(page, "企业海关编号")
            shot(page, "12-参数设置")
        else:
            # 00b 用户管理
            goto(page, "/system/user", None)
            wait_text(page, "用户昵称")
            shot(page, "00b-用户管理")
            # 00c 新增用户弹窗
            page.get_by_role("button", name="新增").first.click()
            wait_text(page, "添加用户")
            shot(page, "00c-新增用户", 900)

        browser.close()
    log("DONE")

if __name__ == "__main__":
    main()
