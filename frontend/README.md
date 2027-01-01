# Freelancer Toolkit 前端

基于 Vite 6 + Vue 3 + TypeScript + Element Plus 2 + Pinia 2 + Vue Router 4 的单页应用。

## 环境要求

- Node.js >= 20.19（推荐 22 LTS）
- npm 10+

> 说明：Element Plus 2.14 传递依赖 `@vueuse/core@15`，其 engines 声明要求 Node >= 22。在 Node 20.11 上安装会有 EBADENGINE 软警告，但不影响安装、类型检查、构建与运行。建议将本地 Node 升级到 20.19+ 或 22 LTS 以消除警告。

## 启动

```bash
npm install
npm run dev      # 开发服务器 http://localhost:5173，/api 代理到 http://localhost:8080
npm run build    # 类型检查 + 生产构建，输出 dist/
npm run preview  # 预览生产构建
```

开发前需先启动后端（见仓库根目录说明），确保 http://localhost:8080 可用。

## 版本锁定

所有依赖版本在 package.json 中精确锁定（不使用 `^`/`~` 范围），保证可复现构建：

| 组件 | 版本 |
|---|---|
| Vue | 3.5.49 |
| Vite | 6.4.6 |
| @vitejs/plugin-vue | 5.2.4 |
| Element Plus | 2.14.10 |
| Pinia | 2.3.1 |
| Vue Router | 4.6.5 |
| Axios | 1.23.0 |
| TypeScript | 5.9.3 |
| vue-tsc | 3.4.5 |

Vite 由 PRD 的 5.x 提升到 **6.4.6**：Vite 5.4.21 命中 1 个 critical（开发服务器远程代码执行 `GHSA-p4f5-76q4-ffq7`，影响 `>=4.0.0 <6.4.6`）及多个 moderate 漏洞；升级到 6.4.6 后 `npm audit` 为 **0 漏洞**，且仍满足 PRD "Vite 5.x+" 约束与 Node 20.11 引擎要求。

## 安全取舍说明（Phase 1）

- **Token 存储**：当前将 Access Token 与 Refresh Token 存于浏览器 `localStorage`（PRD US-012 明确的 Phase 1 取舍）。localStorage 可被同源脚本读取，存在 XSS 窃取风险。
- **生产环境建议**：改用 **HttpOnly Cookie + BFF（Backend for Frontend）** 模式存储 Refresh Token，由服务端持有刷新凭据、前端不接触，从根本上抵御 XSS 窃取。
- **Access Token 刷新**：Axios 响应拦截器在收到 401 时以单飞（single-flight）方式调用 `/api/v1/auth/refresh`，并发的 401 请求排队等待新 Token 后重放原请求；刷新失败则清理本地状态并跳转登录页。刷新接口自身的 401 不触发再次刷新，避免死循环。

## 目录结构

```
src/
├── api/          # 后端接口封装（auth.ts；clients/projects/timeEntries/reports 在后续故事补齐）
├── layouts/      # 主布局（侧边菜单 + 顶栏用户区 + 登出）
├── router/       # 路由表与登录守卫
├── stores/       # Pinia 状态（auth.ts）
├── styles/       # 全局样式
├── types/        # TypeScript 类型定义（对齐后端 DTO 与 ApiResponse 包装体）
├── utils/        # request.ts（Axios 拦截器）、tokenStorage.ts（Token 持久化）
├── views/        # 页面（auth / clients / projects / timeentries / dashboard）
├── App.vue
└── main.ts
```

## 与后端的约定

- 后端统一响应包装体：`{ code, message, data, timestamp, errors? }`，`utils/request.ts` 的 `request<T>()` 自动解包 `data` 并把错误归一化为 `ApiError`。
- 分页字段：`{ items, total, page, size, total_pages }`。
- 字段级校验错误：400 响应的 `errors[].field` 为后端 Java 属性名（如 `email`/`password`/`name`），登录/注册页据此把错误逐条绑定到对应输入框。
