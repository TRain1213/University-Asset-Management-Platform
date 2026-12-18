# 高校实验室资产管控平台

面向高校实验室的设备借还、维修与耗材库存管理系统。设备按件追踪，耗材按数量记账。两类申请都采用一级审核，审核通过后由资产管理员办理实际借出或发放。

[本地运行](#本地运行) · [首次使用](#首次使用) · [测试与验证](#测试与验证) · [常见问题](#常见问题)

## 业务流程

| 模块 | 办理流程 | 关键规则 |
| --- | --- | --- |
| 设备借还 | 申请 → 审核 → 借出 → 归还登记 → 管理员确认 | 一张申请可选同一实验室的多台设备。借出时逐件复核，归还时按件确认，整单进度由明细汇总 |
| 设备维修 | 报修 → 处理 → 维修结案 | 维修期间限制借出，未修复结案后继续保留限制 |
| 耗材管理 | 入库 → 领用申请 → 审核 → 发放 | 申请和审核不预扣库存。发放时校验库存，扣减数量并记录变动前后的余额 |
| 台账与统计 | 目录检索 → 台账维护 → 统计查询 | 设备按状态统计件数，耗材按品目和计量单位展示。库存低于阈值时显示预警，等于阈值时不预警 |

例如，某耗材库存为 8 盒，预警阈值为 6 盒。申请领用 3 盒并通过审核后，库存仍为 8 盒。管理员确认发放后，库存变为 5 盒，首页和库存列表显示预警。

## 角色分工

| 角色 | 主要操作 |
| --- | --- |
| 系统管理员 `SYSTEM_ADMIN` | 管理账号、角色、账号状态和实验室基础信息 |
| 资产管理员 `ASSET_ADMIN` | 维护实验室设备和耗材，审核申请，办理借出、归还确认、维修、入库及发放，查看台账与统计 |
| 使用人员 `USER` | 查询设备和耗材，提交申请，登记归还和报修，查看本人业务进度与历史记录 |

三种角色共用登录入口。公开注册创建普通使用人员账号，管理角色由系统管理员分配。

## 技术与目录

前端使用 Vue 3、Vue Router 和 Vite，后端使用 Java 21、Spring Boot 3.5 和 MyBatis，数据存储在 MySQL 8。浏览器通过同源的 `/api/v1` 接口访问后端，开发时由 Vite 转发请求。

| 路径 | 内容 |
| --- | --- |
| [前端源码](05-系统实现/frontend/src/) | 业务页面、公共组件、路由、会话状态及接口封装 |
| [后端源码](05-系统实现/backend/src/main/java/com/labasset/) | 账号与权限、设备借还、耗材库存、审核、台账和统计 |
| [数据库脚本](05-系统实现/backend/src/main/resources/db/) | 建表、外键、索引及约束核对 |
| [后端测试](05-系统实现/backend/src/test/java/com/labasset/) | 业务规则、数据访问和集成测试 |
| [浏览器测试](05-系统实现/frontend/tests/) | 模拟接口回归和真实业务联调 |

## 本地运行

以下示例使用 Windows PowerShell。准备好 Git、JDK 21、Maven 3.9、MySQL 8.0.16 或更高的 8.0 版本，以及 Node.js 22.12+ 和 npm。确保 `java`、`mvn`、`mysql`、`node` 和 `npm` 可在终端运行。

### 1. 获取项目

```powershell
git clone https://github.com/TRain1213/University-Asset-Management-Platform.git
cd University-Asset-Management-Platform
cd .\05-系统实现\backend
```

### 2. 创建数据库并导入表结构

在当前后端目录启动 MySQL 客户端，使用有建库和建表权限的账号。

```powershell
mysql -h 127.0.0.1 -u root -p --default-character-set=utf8mb4
```

在 MySQL 提示符中依次执行以下命令。建表脚本用于**空数据库**，已有数据的环境请先核对表结构，避免重复导入。

```sql
CREATE DATABASE lab_asset_dev CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE lab_asset_dev;
SOURCE src/main/resources/db/s03-account-lab-session.sql
SOURCE src/main/resources/db/s04-master-data.sql
SOURCE src/main/resources/db/s05-documents-ledger.sql
SOURCE src/main/resources/db/s06-index-check.sql
SHOW TABLES;
EXIT
```

前三个脚本创建表和约束，最后一个脚本核对索引及约束。请为应用准备有该库读写权限的 MySQL 账号。数据库账号与网页登录账号分别管理。

### 3. 初始化并启动后端

回到同一个 PowerShell 窗口。后端默认连接 `127.0.0.1:3306/lab_asset_dev`。下面的命令通过交互输入连接信息，密码不会直接写入命令历史。

```powershell
$env:DB_USER = Read-Host 'MySQL 用户名'
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'MySQL 密码' -AsSecureString)).Password

mvn -B package -DskipTests
$jar = '.\target\lab-asset-backend-0.1.0-SNAPSHOT.jar'
```

首次使用空库时运行一次初始化命令，按提示设置平台账号 `admin` 的密码。初始化完成后进程自动退出。

```powershell
java -jar $jar --labasset.init.enabled=true --labasset.init.exit-after=true
```

正常启动时无需初始化参数。保持该窗口运行。

```powershell
java -jar $jar
```

打开 [后端健康检查](http://127.0.0.1:8080/api/v1/health) 查看服务状态。自定义数据库地址可通过 `DB_URL` 指定，默认连接参数见 [application.properties](05-系统实现/backend/src/main/resources/application.properties)。

### 4. 启动前端

另开一个 PowerShell 窗口，从仓库根目录执行以下命令。

```powershell
cd .\05-系统实现\frontend
npm ci
npm run dev -- --port 5241 --strictPort
```

浏览器访问 **[http://127.0.0.1:5241](http://127.0.0.1:5241)**。开发代理默认指向后端的 `8080` 端口，`5241` 已在后端允许的浏览器来源列表中。

## 首次使用

初始化会创建系统管理员 `admin`、一个演示实验室、一个设备类别和一个耗材类别。设备型号、设备、耗材和业务单据需要自行录入。

1. 使用 `admin` 登录，在人员管理中创建资产管理员并关联演示实验室。通过注册页面创建普通使用人员账号。
2. 使用资产管理员登录，先建型号，再登记设备。新增耗材时设置单位和预警阈值，通过入库单增加库存。
3. 使用普通账号申请设备或耗材，切换到资产管理员完成审核，再办理借出或发放。
4. 设备使用完毕后，由使用人员登记归还，资产管理员逐件确认。耗材发放后可在库存流水中核对数量变化。

## 测试与验证

### 前端构建与浏览器检查

在 `05-系统实现/frontend` 目录执行。浏览器检查需要 Python、Playwright 和 Chromium，使用模拟接口，不写入业务数据库。

```powershell
npm run build
python -m pip install playwright
python -m playwright install chromium
python tests/business_smoke.py
```

### 后端回归与真实业务联调

**仅使用独立测试库。** 测试会写入并清理测试数据。先按上面的建库步骤创建空库 `lab_asset_test`，将 `CREATE DATABASE` 和 `USE` 中的库名都改为测试库名，执行相同的四个脚本，并确保测试账号有相应权限。

在后端目录另开 PowerShell 窗口，设置测试库连接。使用前面构建的 JAR 初始化测试库，已有初始化数据时跳过该条命令。

```powershell
$env:SPRING_PROFILES_ACTIVE = 'local'
$env:SPRING_DATASOURCE_URL = 'jdbc:mysql://127.0.0.1:3306/lab_asset_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true'
$env:SPRING_DATASOURCE_USERNAME = Read-Host '测试库用户名'
$env:SPRING_DATASOURCE_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host '测试库密码' -AsSecureString)).Password

java -jar .\target\lab-asset-backend-0.1.0-SNAPSHOT.jar --labasset.init.enabled=true --labasset.init.exit-after=true --server.port=0
mvn -B test "-Dtest=!BootstrapInitTest,!LiveWorkflowCheck"
```

真实联调需要先安装前端依赖与 Chromium，并释放前端端口 `5241`。等常规回归结束后，在同一测试窗口单独运行以下命令。

```powershell
mvn -B test "-Dtest=LiveWorkflowCheck#browserWorkflow"
```

该测试会启动本地后端和 Vite，分别登录资产管理员与使用人员账号，验证多件设备分次归还，以及耗材入库、申请、审核、发放与库存核对。

## 常见问题

| 现象 | 排查方法 |
| --- | --- |
| 登录或提交时提示来源不允许 | 确认浏览器地址使用 `127.0.0.1:5241` 或 `localhost:5241`，检查后端 `LABASSET_ALLOWED_ORIGINS` 配置 |
| 前端无法连接后端 | 先检查健康接口。若后端改用 `8280`，在启动前端前设置 `$env:VITE_API_TARGET = 'http://127.0.0.1:8280'` |
| 初始化时无法输入密码 | 在交互式终端运行 JAR，或通过 `LABASSET_INIT_ADMIN_PASSWORD` 临时提供初始密码，使用后清除该变量 |
| 登录后看不到设备或耗材管理菜单 | 检查账号角色。系统管理员管理账号和实验室，资产管理员负责器材业务 |
| 审核通过后库存没有减少 | 到耗材申请页面办理实际发放，再核对发放单和库存流水 |
