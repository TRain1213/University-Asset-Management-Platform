"""对生产构建运行模拟接口测试，无需启动后端。"""

from pathlib import Path
from urllib.parse import parse_qs, urlsplit

from playwright.sync_api import expect, sync_playwright

dist = Path(__file__).resolve().parents[1] / "dist"
errors = []
calls = []


def mock(route):
    u = urlsplit(route.request.url)
    if not u.path.startswith("/api/"):
        f = dist / u.path.lstrip("/")
        route.fulfill(path=f if f.is_file() else dist / "index.html")
        return
    calls.append(u)
    q = parse_qs(u.query)
    page = int(q.get("page", [1])[0])
    n = int(q.get("size", [20])[0])
    data = {"total": 0, "page": page, "totalPages": 0, "items": []}
    if u.path.endswith(("/device-categories", "/consumable-categories")):
        if route.request.method == "POST":
            data = route.request.post_data_json
        else:
            data.update(
                total=1,
                totalPages=1,
                items=[
                    {"id": "1", "code": "CAT1", "name": "实验类别", "status": "ENABLED"}
                ],
            )
    if u.path.endswith(("-categories/1", "-categories/1/status")):
        data = {"id": "1", "code": "CAT1", "status": "DISABLED"}
    if u.path.endswith("/auth/me"):
        data = {"id": "1", "username": "demo", "name": "测试", "role": role}
    if u.path.endswith(
        (
            "/labs/options",
            "/device-categories/options",
            "/device-models/options",
            "/consumable-categories/options",
        )
    ):
        data.update(
            total=101,
            totalPages=2,
            items=[
                {"id": str(i), "name": "选项" + str(i), "deviceCategoryId": "1"}
                for i in range((page - 1) * n + 1, min(page * n, 101) + 1)
            ],
        )
    if u.path.endswith(("/devices", "/consumables")):
        count = 21 if u.path.endswith("/devices") else 101
        data.update(
            total=count,
            totalPages=(count + n - 1) // n,
            items=[
                {
                    "id": str(i),
                    "assetNo": "SB" + str(i),
                    "canBorrow": True,
                    "displayStatus": "AVAILABLE",
                    "code": "HC" + str(i),
                    "labId": "1",
                    "labName": "实验室",
                    "name": "测试" + str(i),
                    "unit": "盒",
                    "stock": 5,
                    "warningThreshold": 8,
                    "warningState": "LOW",
                    "status": "ENABLED",
                }
                for i in range((page - 1) * n + 1, min(page * n, count) + 1)
            ],
        )
    if u.path.endswith("/consumable-applications") and role == "ASSET_ADMIN":
        data.update(
            total=1,
            totalPages=1,
            items=[
                {
                    "id": "1",
                    "applyNo": "CA01",
                    "applicant": {"name": "测试"},
                    "reviewStatus": "APPROVED",
                    "executionStatus": "NOT_ISSUED",
                    "items": [
                        {
                            "consumable": {
                                "consumableId": "1",
                                "name": "手套",
                                "unit": "盒",
                            },
                            "appliedQuantity": 3,
                        }
                    ],
                }
            ],
        )
    if "/devices/" in u.path:
        key = u.path.split("/")[-1]
        data = {"id": key, "assetNo": "SB" + key, "labId": "1", "canBorrow": True}
    if u.path.endswith("/consumables/1"):
        data = {"stock": 8, "warningThreshold": 6, "unit": "盒"}
    if u.path.endswith("/stats/home"):
        data = {"deviceCount": 21, "warningItemCount": 101}
    if u.path.endswith("/stats/items"):
        data = {
            "rows": [
                {
                    "consumableId": 1,
                    "itemCode": q.get("itemCode", ["HC1"])[0],
                    "name": "测试",
                    "unit": "盒",
                    "issuedQuantity": 3,
                }
            ]
        }
    route.fulfill(json={"code": "OK", "data": data})


with sync_playwright() as pw:
    browser = pw.chromium.launch()
    p = browser.new_page()
    p.set_default_timeout(2500)
    p.on("pageerror", lambda e: errors.append(str(e)))
    p.on(
        "console",
        lambda m: errors.append(m.text[:150]) if m.type == "warning" else None,
    )
    p.route("**/*", mock)

    def goto(path):
        p.goto("http://localhost/" + path)

    def t(key):
        return p.locator('[data-test="' + key + '"]')

    try:
        role = "USER"
        goto("devices")
        t("device-pick-SB1").check()
        t("device-next").click()
        t("device-pick-SB11").check()
        t("device-apply").click()
        expect(t("picked-summary")).to_contain_text("已选 2 件")
        print("catalog OK")
        goto("device-applications")
        t("apply-create-open").click()
        expect(t("apply-detail-panel")).to_have_count(0)
        expect(p.locator(".mask > .dialog")).to_have_count(1)
        t("pick-SB1").check()
        t("pick-next").click()
        t("pick-SB21").check()
        expect(t("picked-summary")).to_contain_text("2 件")
        t("pick-prev").click()
        expect(t("pick-SB1")).to_be_checked()
        print("devices OK")
        for role, path, button, key in [
            (
                "USER",
                "consumable-applications",
                "capply-create-open",
                "capply-item-select",
            ),
            ("ASSET_ADMIN", "inbound-orders", "inbound-create-open", "form-consumable"),
        ]:
            goto(path)
            t(button).click()
            for i in range(5):
                t(key + "-next").click()
                expect(t(key + "-total")).to_contain_text("第 " + str(i + 2) + " /")
            t(key).select_option("101")
            expect(t(key)).to_have_value("101")
            print(path, "OK")
        goto("devices")
        for field in ["filter-lab", "filter-category"]:
            select = t(field)
            select.locator("..").locator(".option-search").click()
            select.locator("..").locator("input").fill("选项101")
            select.select_option("101")
            expect(select).to_have_value("101")
        t("device-create-open").click()
        t("dlg-submit").click()
        expect(t("dlg-error")).to_contain_text("资产编号")
        model = t("dlg-model")
        model.locator("..").locator(".option-search").click()
        model.locator("..").locator("input").fill("选项101")
        model.select_option("101")
        expect(model).to_have_value("101")
        print("master data OK")
        for prefix, path in [
            ("dc", "device-categories"),
            ("cc", "consumable-categories"),
        ]:
            goto(path)
            expect(t(prefix + "-table")).to_contain_text("实验类别")
            t(prefix + "-create-open").click()
            t("dlg-code").fill("CAT2")
            t("dlg-name").fill("新增类别")
            with p.expect_request(
                lambda req, path=path: (
                    req.method == "POST" and req.url.endswith("/" + path)
                )
            ):
                t("dlg-submit").click()
            expect(t("page-action")).to_contain_text("CAT2")
            t(prefix + "-edit").click()
            t("dlg-name").fill("编辑类别")
            with p.expect_request(
                lambda req, path=path: (
                    req.method == "PUT" and req.url.endswith("/" + path + "/1")
                )
            ):
                t("dlg-submit").click()
            expect(t("page-action")).to_contain_text("已保存类别")
            with p.expect_request(
                lambda req, path=path: (
                    req.method == "PUT" and req.url.endswith("/" + path + "/1/status")
                )
            ):
                t(prefix + "-toggle").click()
            expect(t("page-action")).to_contain_text("已停用")
            p.once("dialog", lambda dialog: dialog.accept())
            with p.expect_request(
                lambda req, path=path: (
                    req.method == "DELETE" and req.url.endswith("/" + path + "/1")
                )
            ):
                t(prefix + "-delete").click()
            expect(t("page-action")).to_contain_text("已删除类别")
        print("categories OK")
        goto("statistics/consumable-issues")
        category = t("stats-issue-filter-category")
        category.locator("..").locator(".option-search").click()
        category.locator("..").locator("input").fill("选项101")
        category.select_option("101")
        expect(category).to_have_value("101")
        t("stats-issue-filter-q").fill("00123")
        calls.clear()
        t("stats-issue-submit").click()
        expect(t("stats-issue-table")).to_contain_text("00123")
        assert not any(u.path.endswith("/consumables") for u in calls)
        print("exact OK")
        goto("statistics/consumable-stock")
        expect(t("stats-stock-total")).to_have_text("101")
        for i in range(5):
            t("stats-stock-next").click()
            expect(t("stats-stock-pageinfo")).to_contain_text("第 " + str(i + 2) + " /")
        expect(t("stats-stock-summary")).to_contain_text("本页 1 个")
        print("summary OK")
        goto("consumable-applications")
        t("capply-issue-open").click()
        expect(t("capply-issue-dialog")).to_contain_text("预计剩余 5 盒")
        expect(t("capply-issue-dialog")).to_contain_text("将低于预警阈值")
        print("preview OK")
        p.set_viewport_size({"width": 390, "height": 820})
        goto("home/asset")
        expect(t("home-device-count")).to_have_text("21")
        expect(p.locator(".feed").first).to_be_visible()
        expect(p.locator(".rail")).not_to_be_visible()
        p.locator(".nav-toggle").click()
        expect(p.locator(".rail")).to_be_visible()
        p.locator('.rail a[href="/devices"]').click()
        expect(p.locator(".rail")).not_to_be_visible()
        expect(t("device-readonly")).to_have_count(0)
        t("device-create-open").click()
        expect(t("dlg-submit")).to_be_visible()
        for selector in [".app-shell__main", ".filters", ".dialog"]:
            assert p.locator(selector).evaluate(
                "el => el.scrollWidth <= el.clientWidth + 1"
            ), selector
        print("mobile layout OK")
    finally:
        if errors:
            print(errors)
        browser.close()
    assert not errors
