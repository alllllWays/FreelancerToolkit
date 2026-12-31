# Freelancer Toolkit

面向自由职业者的轻量项目管理工具：客户管理 + 项目追踪 + 时间记录 + 报表。

## 环境要求

| 组件 | 版本 | 说明 |
|------|------|------|
| Java | 21 LTS | 必须 JDK 21+ |
| Maven | 3.6.3+ | 项目自带 mvnw |
| PostgreSQL | 15+ | 本地安装 |
| Node.js | 20+ | 前端开发（Phase 2） |

### 验证环境

```bash
java -version
# openjdk version "21.x.x"

mvn -v
# Apache Maven 3.6.3+

psql --version
# psql (PostgreSQL) 15+
```

## 数据库准备

1. 确保 PostgreSQL 服务已启动
2. 创建开发库和测试库：

```sql
CREATE DATABASE freelancer_toolkit;
CREATE DATABASE freelancer_toolkit_test;
```

3. 配置环境变量（或在 IDEA Run Configuration 中设置）：

```bash
export DB_USERNAME=postgres
export DB_PASSWORD=your_password
export JWT_SECRET=your-random-secret-key-at-least-32-bytes-long
```

> Windows PowerShell:
> ```powershell
> $env:DB_USERNAME="postgres"
> $env:DB_PASSWORD="your_password"
> $env:JWT_SECRET="your-random-secret-key-at-least-32-bytes-long"
> ```

## 启动

```bash
# 开发环境（默认 dev profile）
./mvnw spring-boot:run

# 运行测试
./mvnw test
```

启动后访问健康检查：http://localhost:8080/api/health

## 项目结构

```
src/main/java/com/freelancer/toolkit/
├── FreelancerToolkitApplication.java
├── config/            # 配置类（Security, JWT, Web）
├── common/            # 公共组件（响应体, 异常处理, 安全工具）
├── auth/              # 认证模块
├── client/            # 客户管理
├── project/           # 项目管理
├── timeentry/         # 时间记录
└── report/            # 报表
```

## 技术栈

- **后端**: Java 21 + Spring Boot 4.2.1 + Spring Security 7 + Spring Data JPA + PostgreSQL + Flyway
- **前端**: Vue 3 + Vite + Element Plus + Pinia + TypeScript（待实现）
- **认证**: JWT (Access Token 15min + Refresh Token 7天 rotation)

## API 概览

| 模块 | 路径前缀 | 说明 |
|------|---------|------|
| 健康检查 | `/api/health` | 无需认证 |
| 认证 | `/api/v1/auth/**` | 注册/登录/刷新/登出 |
| 客户 | `/api/v1/clients` | CRUD（需认证） |
| 项目 | `/api/v1/projects` | CRUD + 状态机（需认证） |
| 时间记录 | `/api/v1/time-entries` | 计时/手动录入/列表（需认证） |
| 报表 | `/api/v1/reports` | 工时统计/项目分布（需认证） |

## Git 提交规范

```
feat: 新功能
fix: 修复
refactor: 重构
docs: 文档
test: 测试
chore: 构建/工具
```
