# 高校实验室资产管控平台 · 前端骨架

## 这是什么

前端工程骨架，用于答辩本地/局域网演示。当前阶段**只有布局骨架**：

- 页面：一个「C · 极简分栏」占位页（`src/views/SkeletonView.vue`），左侧 194px 导航栏 + 右侧顶栏 + 两栏空面板；
- 导航、面板内容全部是占位，**没有业务页面、没有业务数据**；
- **不连接后端**：无 axios/fetch、无请求层、无登录、无角色切换；
- 路由只注册了一个 `/` 占位路由；业务路由、列表/表单样板页属于后续子项。

技术栈：Vite + Vue 3 + Element Plus（全量引入）+ vue-router，纯 JavaScript，无 TypeScript、无 Tailwind、无 ESLint/Prettier。

## 环境

- Node.js v24.11.0
- npm 10.8.2

## 命令

```bash
npm install     # 安装依赖
npm run dev     # 本地开发，默认 http://127.0.0.1:5173
npm run build   # 生产构建，输出到 dist/
npm run preview # 预览构建产物（可选）
```

### 默认端口

开发服务器端口为 Vite 默认的 **5173**（监听 `127.0.0.1`）。若 5173 已被**占用**（EADDRINUSE），Vite 会自动顺延到 **5174**，以终端打印的 URL 为准。

**本机实测例外**：这台机器的 `5141–5240` 被 Windows 保留（Hyper-V/WinNAT 的 `excludedportrange`），绑定 5173/5174 会直接报 `EACCES` 而不是顺延。此时显式指定端口：

```bash
npm run dev -- --port 5241 --strictPort
```

## 目录

```
frontend/
├── index.html            # 入口 HTML
├── package.json          # 依赖与脚本
├── vite.config.js        # Vite 配置（Vue 插件、dev 端口、dist 输出）
├── .gitignore            # 忽略 node_modules / dist / .vite / *.local
├── README.md
└── src/
    ├── main.js           # 应用入口：注册 router 与 Element Plus（全量）
    ├── App.vue           # 根组件，仅承载 router-view
    ├── router/index.js   # 路由表（当前只有 / 占位路由）
    ├── views/SkeletonView.vue  # C · 极简分栏 骨架页
    └── styles/theme.css  # 设计令牌、基础排版、导航项与面板样式、Element Plus 主色覆盖
```

## 主题

`src/styles/theme.css` 定义 C · 极简分栏的设计令牌：`--rail: 194px`、`--radius: 2px`、`--accent: #353841`、`--tint: #f0f0f2`、`--line: #e8ebf0`、`--muted: #606978`，并把 Element Plus 主色覆盖为 `#353841`。

> 注意：`dist/` 为构建产物，不纳入版本管理。