# lab-asset-backend｜S01 后端底座

高校实验室资产管控平台的后端工程。当前只完成施工单 **S01**：能启动、有健康接口、有统一响应与全局异常、数据源走外部配置。
不含业务表、登录、鉴权、前端；这些属于 S02 及之后，未放行。

## 环境

- JDK 21（实测 Oracle JDK 21.0.10）
- Maven 3.9（实测 3.9.15，aliyun 镜像）
- MySQL 8.0（服务端 8.0.46；S01 只做探活，不建表）

## 构建与运行

```
mvn -B -DskipTests package
java -jar target/lab-asset-backend-0.1.0-SNAPSHOT.jar
```

默认端口 8080，无 context-path。

## 外部配置（不在仓库里写真实凭据）

配置项按优先级从高到低：命令行参数 → 环境变量 → `application.properties` 默认占位值。

| 环境变量 | 含义 | 默认（占位，连不上属预期） |
|---|---|---|
| `DB_URL` | JDBC 连接串 | `jdbc:mysql://127.0.0.1:3306/lab_asset_dev?...` |
| `DB_USER` | 数据库账号 | `lab_asset` |
| `DB_PASSWORD` | 数据库密码 | 空 |
| `SERVER_PORT` | 端口 | `8080` |

本机做法：把私有配置放在**工程根目录**（不要放 `src/main/resources`，否则会被打进 jar），文件名 `application-local.properties`，然后：

```
java -jar target/lab-asset-backend-0.1.0-SNAPSHOT.jar --spring.profiles.active=local
```

`application-local.properties` 已在 `.gitignore` 里排除。当前本机已配好 `lab_asset_dev` 专用账号，密码只在该文件里。

## 接口

`GET /api/v1/health`（API-095）

- 200：`{"id":"health","code":"OK","requestId":"...","data":{"status":"UP"}}`，带 `X-Request-Id`、`Cache-Control: no-store`
- 503：`{"id":"...","code":"SERVICE_UNAVAILABLE","requestId":"...","data":{"message":"服务暂不可用"}}`
- 响应体只有存活状态，不含库连接、版本、配置、表名、记录数

失败响应统一 `{id, code, requestId, data}`，`code` 取 OpenAPI `ErrorEnvelope.code` 的 25 个枚举值之一，`data.message` 为通用文案，不含堆栈、SQL、类名。`X-Request-Id` 由过滤器生成或沿用调用方传入（1—64 位合法字符），同时写入日志 MDC。

## 已完成 / 未完成

| 项 | 状态 |
|---|---|
| 依赖解析、编译、打包 | 已验证（Maven BUILD SUCCESS） |
| 启动监听 8080 | 已验证（Started、Tomcat started） |
| 400/422/500 统一结构、无堆栈 | 已验证（`ErrorHandlingTest`，触发体只在 src/test） |
| 未知路径 404 统一结构 | 已验证（测试 + 运行态 curl） |

| 数据库可用 → 200 `{"data":{"status":"UP"}}` | 已验证（隔离库 lab_asset_dev，200、4 ms） |
| 依赖不可用 → 503 | 已验证（独立实例指向不可达端口） |
| 建业务表、登录、鉴权、前端 | 未做（未放行） |

## 已知提示

启动时 `ClassPathMapperScanner: No MyBatis mapper was found in '[com.labasset]'` 是预期告警：S01 还没建 Mapper，S03 起才有。