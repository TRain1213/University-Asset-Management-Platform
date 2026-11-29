# 高校实验室资产管控平台

本目录为独立精简副本，在保持数据库表结构、接口路径、返回字段与全部 175 项自动化测试不变的前提下，将重复逻辑收口到公共工具/组件中，便于阅读与二次开发。

## 一、目录结构一览

- `backend/`：Spring Boot 3.5 + MyBatis + MySQL 8 后端
  - `com.labasset.common`：公共基础工具（读懂这里就能看懂全局约定）
    - `Strings.java`：空白字符串转 `null`（`blankToNull`）
    - `Pages.java`：分页参数 `page` / `size` 校验与偏移量计算
    - `Ids.java`：所有路径/查询 ID 的统一解析与校验
    - `DocumentNos.java`：业务单号（`DA-`、`CA-`、`RK-`、`SI-`）生成与唯一键冲突重试
    - `Times.java` / `Instants.java`：统一 UTC 时间转换
    - `BusinessException.java` / `GlobalExceptionHandler.java`：统一异常与错误码返回
  - 业务模块（每个模块都遵循 `Controller -> Service -> Mapper` 三层直白结构）：
    - `auth` / `user` / `lab`：登录鉴权、人员管理、实验室管理
    - `catalog` / `masterdata`：设备类别、耗材类别、设备型号
    - `device` / `apply` / `borrow` / `returning`：设备目录、借用申请审核、借出、归还确认
    - `repair`：设备报修与维修记录
    - `consumable` / `inbound` / `consume` / `stock`：耗材目录、入库单、领用申请、发放单、库存流水
    - `audit` / `ledger` / `stats` / `myrecord`：审核追溯、资产台账、统计报表、个人历史
- `frontend/`：Vue 3 + Vite 原生轻量前端（无第三方 UI 库依赖）
  - `src/api/`：按业务模块拆分的 HTTP 请求封装
  - `src/utils/format.js`：统一时间格式化（`shortTime` / `shortTimeDash`）
  - `src/utils/navMenu.js`：左侧菜单按角色过滤配置
  - `src/utils/homeFeeds.js`：首页「最新动态」各卡片数据映射与状态翻译
  - `src/composables/useListPage.js`：列表页通用分页、错误提示与加载状态管理
  - `src/components/AppSideNav.vue`：全局左侧导航栏
  - `src/components/AppPagination.vue`：通用列表分页栏组件
  - `src/views/`：各业务页面

## 二、本地启动与测试命令

1. **后端全量测试（独立测试库 `lab_asset_test`）**：
   ```powershell
   cd D:\毕设\05-系统实现\backend
   $env:SPRING_PROFILES_ACTIVE='local'
   $env:SPRING_DATASOURCE_URL='jdbc:mysql://127.0.0.1:3306/lab_asset_test?connectionTimeZone=UTC&forceConnectionTimeZoneToSession=true&characterEncoding=utf8&useSSL=false&allowPublicKeyRetrieval=true'
   mvn -B test "-Dtest=*Test,!BootstrapInitTest" "-Dsurefire.failIfNoSpecifiedTests=false"
   ```
2. **前端构建**：
   ```powershell
   cd D:\毕设\05-系统实现\frontend
   npm run build
   ```
