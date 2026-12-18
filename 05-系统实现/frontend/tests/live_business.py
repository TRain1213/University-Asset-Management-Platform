import os
import subprocess
import sys
import time
from datetime import datetime, timedelta
from urllib.error import URLError
from urllib.request import urlopen

from playwright.sync_api import expect, sync_playwright

port, admin, user, item = sys.argv[1:]
url = "http://127.0.0.1:5241"
server = subprocess.Popen(
    ["node", "node_modules/vite/bin/vite.js", "--port", "5241", "--strictPort"],
    env={**os.environ, "VITE_API_TARGET": "http://127.0.0.1:" + port},
    stdout=subprocess.DEVNULL,
)


def login(username):
    p = b.new_page()
    p.set_default_timeout(5000)
    p.on("pageerror", lambda e: print("ERR", e))
    p.on(
        "response",
        lambda r: print("HTTP", r.status, r.url) if r.status >= 400 else None,
    )
    p.goto(url + "/login")
    t(p, "login-username").fill(username)
    t(p, "login-password").fill(os.environ["FIXTURE_PASSWORD"])
    t(p, "login-submit").click()
    p.wait_for_url("**/home/**")
    return p


def t(p, key):
    return p.locator('[data-test="' + key + '"]')


try:
    with sync_playwright() as pw:
        b = pw.chromium.launch()
        for _ in range(60):
            if server.poll() is not None:
                raise RuntimeError("Vite 未能启动，请检查 5241 端口")
            try:
                with urlopen(url, timeout=1):
                    break
            except URLError:
                time.sleep(0.2)
        else:
            raise RuntimeError("Vite 启动超时")
        a = login(admin)
        u = login(user)
        print("LIVE login OK")
        a.goto(url + "/inbound-orders")
        t(a, "inbound-create-open").click()
        t(a, "form-consumable").select_option(item)
        t(a, "form-quantity").fill("0")
        t(a, "form-submit").click()
        expect(t(a, "form-error")).to_contain_text("整数")
        t(a, "form-quantity").fill("8")
        t(a, "form-submit").click()
        expect(t(a, "inbound-table")).to_contain_text("S40")
        print("LIVE inbound OK")
        u.goto(url + "/consumable-applications")
        t(u, "capply-create-open").click()
        t(u, "capply-item-select").select_option(item)
        t(u, "capply-quantity-input").fill("3")
        t(u, "capply-purpose").fill("教学实验")
        t(u, "capply-submit").click()
        expect(t(u, "capply-table")).to_contain_text("S40")
        print("LIVE application OK")
        a.goto(url + "/consumable-applications")
        consumable = a.locator("tr").filter(has_text="S40 浏览器联调")
        t(consumable, "capply-review-open").click()
        t(a, "capply-review-opinion").fill("同意")
        t(a, "capply-review-submit").click()
        t(consumable, "capply-issue-open").click()
        expect(t(a, "capply-issue-dialog")).to_contain_text("预计剩余 5")
        t(a, "capply-issue-submit").click()
        expect(t(a, "capply-table")).to_contain_text("已发放")
        print("LIVE issue OK")
        a.goto(url + "/statistics/consumable-issues")
        t(a, "stats-issue-filter-q").fill("S40C-E2E")
        t(a, "stats-issue-submit").click()
        expect(t(a, "stats-issue-quantity")).to_have_text("3")
        expect(t(a, "stats-issue-stock")).to_have_text("5")
        print("LIVE stats OK")

        u.goto(url + "/device-applications")
        t(u, "apply-create-open").click()
        for asset in ["S40C-A1", "S40C-A2"]:
            t(u, "pick-" + asset).check()
        t(u, "create-submit").click()
        expect(t(u, "create-error")).to_contain_text("借用用途")
        t(u, "create-purpose").fill("联调")
        t(u, "create-return-at").fill(
            (datetime.now() + timedelta(days=2)).strftime("%Y-%m-%dT%H:%M")
        )
        t(u, "create-submit").click()
        expect(t(u, "apply-table")).to_contain_text("待审核")
        a.goto(url + "/device-applications")
        application = (
            a.locator("tr").filter(has_text="S40 账号").filter(has_text="联调")
        )
        t(application, "apply-review-open").click()
        t(a, "review-opinion").fill("同意")
        t(a, "review-submit").click()
        t(application, "apply-lend-open").click()
        t(a, "lend-submit").click()
        expect(t(a, "apply-table")).to_contain_text("已借出")
        print("LIVE lend OK")
        for asset, status in [("S40C-A1", "部分已还"), ("S40C-A2", "已全部归还")]:
            u.goto(url + "/device-borrows")
            row = u.locator("tr").filter(has_text=asset)
            t(row, "borrow-register-open").click()
            t(u, "return-note").fill("完好")
            t(u, "return-submit").click()
            expect(t(u, "return-submit")).to_have_count(0)
            a.goto(url + "/device-returns")
            t(a.locator("tr").filter(has_text=asset), "return-confirm-open").click()
            t(a, "confirm-remark").fill("已确认")
            t(a, "confirm-submit").click()
            expect(t(a, "confirm-submit")).to_have_count(0)
            u.goto(url + "/device-applications")
            expect(t(u, "apply-table")).to_contain_text(status)
            print("LIVE return OK", asset)
        b.close()
finally:
    server.terminate()
    server.wait()
