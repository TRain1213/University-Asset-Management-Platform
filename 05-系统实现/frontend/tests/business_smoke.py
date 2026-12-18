"""对生产构建运行模拟接口测试，无需启动后端。"""
from playwright.sync_api import sync_playwright, expect
from urllib.parse import urlsplit, parse_qs
from pathlib import Path
dist = Path(__file__).resolve().parents[1] / 'dist'
errors = []
calls = []

def mock(route):
    u = urlsplit(route.request.url)
    if not u.path.startswith('/api/'):
        f = dist / u.path.lstrip('/')
        route.fulfill(path=f if f.is_file() else dist / 'index.html')
        return
    calls.append(u)
    q = parse_qs(u.query)
    page = int(q.get('page', [1])[0])
    n = int(q.get('size', [20])[0])
    data = dict(total=0, page=page, totalPages=0, items=[])
    if u.path.endswith('/auth/me'):
        data = dict(id='1', username='demo', name='测试', role=role)
    if u.path.endswith(('/devices', '/consumables')):
        count = 21 if u.path.endswith('/devices') else 101
        data.update(total=count, totalPages=(count + n - 1) // n, items=[dict(id=str(i), assetNo='SB' + str(i), canBorrow=True, code='HC' + str(i), labId='1', labName='实验室', name='测试' + str(i), unit='盒', stock=5, warningThreshold=8, warningState='LOW', status='ENABLED') for i in range((page - 1) * n + 1, min(page * n, count) + 1)])
    if u.path.endswith('/consumable-applications') and role == 'ASSET_ADMIN':
        data.update(total=1, totalPages=1, items=[dict(id='1', applyNo='CA01', applicant=dict(name='测试'), reviewStatus='APPROVED', executionStatus='NOT_ISSUED', items=[dict(consumable=dict(consumableId='1', name='手套', unit='盒'), appliedQuantity=3)])])
    if '/devices/' in u.path:
        key = u.path.split('/')[-1]
        data = dict(id=key, assetNo='SB' + key, labId='1', canBorrow=True)
    if u.path.endswith('/consumables/1'):
        data = dict(stock=8, warningThreshold=6, unit='盒')
    if u.path.endswith('/stats/items'):
        data = dict(rows=[dict(consumableId=1, itemCode=q.get('itemCode', ['HC1'])[0], name='测试', unit='盒', issuedQuantity=3)])
    route.fulfill(json=dict(code='OK', data=data))
with sync_playwright() as pw:
    browser = pw.chromium.launch()
    p = browser.new_page()
    p.set_default_timeout(2500)
    p.on('pageerror', lambda e: errors.append(str(e)))
    p.on('console', lambda m: errors.append(m.text[:150]) if m.type == 'warning' else None)
    p.route('**/*', mock)

    def goto(path):
        p.goto('http://localhost/' + path)

    def t(key):
        return p.locator('[data-test="' + key + '"]')
    try:
        role = 'USER'
        goto('devices')
        t('device-pick-SB1').check()
        t('device-next').click()
        t('device-pick-SB11').check()
        t('device-apply').click()
        expect(t('picked-summary')).to_contain_text('已选 2 件')
        print('catalog OK')
        goto('device-applications')
        t('apply-create-open').click()
        t('pick-SB1').check()
        t('pick-next').click()
        t('pick-SB21').check()
        expect(t('picked-summary')).to_contain_text('2 件')
        t('pick-prev').click()
        expect(t('pick-SB1')).to_be_checked()
        print('devices OK')
        for role, path, button, key in [('USER', 'consumable-applications', 'capply-create-open', 'capply-item-select'), ('ASSET_ADMIN', 'inbound-orders', 'inbound-create-open', 'form-consumable')]:
            goto(path)
            t(button).click()
            for i in range(5):
                t(key + '-next').click()
                expect(t(key + '-total')).to_contain_text('第 ' + str(i + 2) + ' /')
            t(key).select_option('101')
            expect(t(key)).to_have_value('101')
            print(path, 'OK')
        goto('statistics/consumable-issues')
        t('stats-issue-filter-q').fill('00123')
        calls.clear()
        t('stats-issue-submit').click()
        expect(t('stats-issue-table')).to_contain_text('00123')
        assert not any((u.path.endswith('/consumables') for u in calls))
        print('exact OK')
        goto('statistics/consumable-stock')
        expect(t('stats-stock-total')).to_have_text('101')
        for i in range(5):
            t('stats-stock-next').click()
            expect(t('stats-stock-pageinfo')).to_contain_text('第 ' + str(i + 2) + ' /')
        expect(t('stats-stock-summary')).to_contain_text('本页 1 个')
        print('summary OK')
        goto('consumable-applications')
        t('capply-issue-open').click()
        expect(t('capply-issue-dialog')).to_contain_text('预计剩余 5 盒')
        expect(t('capply-issue-dialog')).to_contain_text('将低于预警阈值')
        print('preview OK')
    finally:
        if errors:
            print(errors)
        browser.close()
    assert not errors
