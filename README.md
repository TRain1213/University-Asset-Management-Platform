# 高校实验室资产管控平台

一个面向单校区的实验室资产管理平台：设备借还、耗材库存与领用、角色权限与留痕。

- 设备线：登记 → 申请 → 审核 → 整单借出 → 按件归还 → 确认 → 报修 → 维修 → 台账
- 耗材线：建档 → 入库 → 领用申请 → 审核 → 发放扣库 → 流水 → 统计
- 支撑：认证与会话、三层权限、幂等写接口、业务留痕、本人历史

> 本仓库**只放程序本体**（后端 + 前端源码与构建配置）。论文、施工记录、测试记录、审核记录、需求与设计文档、答辩材料不在仓库内。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 后端 | Java 21、Spring Boot 3.5、MyBatis 3.0、MySQL 8.0 |
| 前端 | Vue 3.5、Vite 7、Element Plus 2.14 |
| 数据库 | MySQL 8.0（22 张业务表 + 3 张技术表） |
| 认证 | Cookie 会话（只存 SHA-256 摘要）+ CSRF 双令牌（HMAC 派生） |

## 目录

```
05-源码/
  backend/                  Spring Boot 后端
    src/main/java/com/labasset/
      auth/ user/ lab/ catalog/     认证、人员、实验室、分类与型号
      device/ apply/ borrow/ returning/ repair/   设备线
      consumable/ consume/ inbound/ stock/       耗材线
      ledger/ stats/ myrecord/ audit/            台账、统计、本人历史、留痕
      idempotency/ common/                       幂等、统一信封与异常
    src/main/resources/
      application.properties          默认配置（不含凭据）
      db/s03-*.sql s04-*.sql s05-*.sql 建表脚本（按顺序执行）
      security/api-roles.json         接口—角色规则（默认拒绝）
      security/api-idempotency.json   必须带幂等键的写接口清单
  frontend/                 Vue 3 前端
    src/views/              29 个页面
    src/api/                按领域拆分的请求模块
    src/components/AppSideNav.vue 全局侧栏
```

## 本地运行

### 1) 数据库

```sql
-- 用 MySQL 8.0 建库并授权（示例）
CREATE DATABASE lab_asset_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'lab_asset'@'127.0.0.1' IDENTIFIED BY '<你的口令>';
GRANT ALL PRIVILEGES ON lab_asset_dev.* TO 'lab_asset'@'127.0.0.1';
```

按顺序执行建表脚本（25 张表）：

```powershell
cd 05-源码/backend/src/main/resources/db
Get-Content s03-account-lab-session.sql | mysql -h 127.0.0.1 -u lab_asset -p lab_asset_dev
Get-Content s04-master-data.sql          | mysql -h 127.0.0.1 -u lab_asset -p lab_asset_dev
Get-Content s05-documents-ledger.sql     | mysql -h 127.0.0.1 -u lab_asset -p lab_asset_dev
```

### 2) 后端

复制 `application-local.properties.example` 为 `application-local.properties` 并填上你自己的数据库口令（**该文件已在 .gitignore 中，不要提交**）。

```powershell
cd 05-源码/backend
$env:SPRING_PROFILES_ACTIVE='local'
mvn -DskipTests package
java -jar target\lab-asset-backend-0.1.0-SNAPSHOT.jar --server.port=8280
```

> 本机 8080 可能落在 Windows 的保留端口段，换 8280 更省事。
> 健康检查：`GET /api/v1/health` 返回 200。

### 3) 初始化第一个系统管理员

```powershell
$env:SPRING_PROFILES_ACTIVE='local'
$env:LABASSET_INIT_ADMIN_PASSWORD='<自定义口令>'
java -jar target\lab-asset-backend-0.1.0-SNAPSHOT.jar `
    --labasset.init.enabled=true --labasset.init.exit-after=true --server.port=8280
```

会建 4 条种子：`admin`（系统管理员）、`DEMO-LAB-01`（演示实验室）、`DEMO-DEV-CAT-01`、`DEMO-CON-CAT-01`。
重复执行不会新增、不会重置口令（口令只存 PBKDF2 哈希）。

### 4) 前端

```powershell
cd 05-源码/frontend
npm install
$env:VITE_API_TARGET='http://127.0.0.1:8280'
npm run dev -- --port 5241 --strictPort
```

打开 <http://127.0.0.1:5241>。后端地址由 `vite.config.js` 读取 `VITE_API_TARGET`，默认 `http://127.0.0.1:8080`。

## 测试

`src/test/java` 下是 35 个 `*LocalCheck` 类（34 个可执行，`S08InitLocalCheck` 是初始化手工步骤）。测试要跑在**独立测试库**上，别对着有业务数据的库跑：

```powershell
$env:SPRING_PROFILES_ACTIVE='local'
$env:SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/lab_asset_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true'
mvn -B test "-Dtest=*LocalCheck,!S08InitLocalCheck" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## 几个值得注意的实现约定

- **统一信封**：所有接口返回 `{id, code, requestId, data}`；失败带 `code` 与 `requestId`，前端错误条会显示请求号，便于按请求号查日志。
- **设备状态不落库**：六种展示态由「有效借用 + 未闭合报修 + 启用状态」在查询时推导。
- **固定锁序**：幂等键 → 实验室行（多实验室按 ID 升序）→ 单据头 → 设备行（ID 升序）/ 耗材行 → 事实重验。
- **库存单余额 + 强制流水**：方向与来源单据、来源互斥、`变动后 = 变动前 + 变动量` 三条由数据库 CHECK 兜底。
- **单位一旦被引用就锁定**，不做跨单位换算，换单位请另建品目。
- **权限默认拒绝**：`security/api-roles.json` 启动加载；角色无权返回 403，越权（有权限但对象不属于你）返回 404。
- **写接口幂等**：清单内的接口必须带 `Idempotency-Key`，同键同载荷回放、同键异载荷 409。

## 许可

个人毕业设计作品，仅供学习参考。