# 出行轨迹分析与旅游智能服务平台

这是 Vue + Vite 前端和 Express AI 后端项目，不需要创建 Java 或 Maven 工程。

## 在 IntelliJ IDEA 中运行

1. 用 **File → Open** 打开 `package.json` 所在的项目根目录。安装 Node.js 22+（含 npm），并在 IDEA 中选择该解释器。如果 IDEA 不支持 JavaScript / Node.js 运行配置，可以直接使用内置终端。
2. 在项目根目录执行 `npm ci` 安装依赖。
3. 保留已有的 `.env`；如果没有，复制 `.env.example` 为 `.env`。地图功能需要 `VITE_AMAP_KEY`，旅游 AI 功能需要 `SILICONFLOW_API_KEY`。不要提交密钥；如果密钥曾推送到共享仓库，建议轮换。
4. 已配置 AI 密钥时，在右上角选择 **Full Stack** 并点击运行，一次启动前端和 AI 后端。只看网页时可运行 **Frontend**（或执行 `npm run dev`）。打开前端运行窗口显示的地址，通常是 `http://localhost:5173`。
5. 如果只启动了前端，使用旅游 AI 时还需要运行 **AI Backend** 配置（或在另一个终端执行 `npm start`）。后端默认使用 `10001` 端口，Vite 会转发 AI 请求。如果修改 `.env` 中的 `PORT`，请重启两个进程。

如需由 Express 同时提供前端页面和 AI 接口，先执行 `npm run build`，再执行 `npm start`，访问 `http://localhost:10001`（或配置的端口）。

## 演示账号与系统开关

当前演示版使用 `src/server.js` 中的两个固定账号，不需要配置账号数据库或 Render 账号环境变量。登录成功或失败都会弹出提示。管理员登录后可在模式选择页切换系统开放状态；关闭时普通用户不能登录或调用系统 API，管理员仍可登录并重新开放。系统开关保存在服务进程内存中，Render 重启或重新部署后会按 `SYSTEM_START_OPEN` 恢复。

这是用于功能演示的固定账号。若 GitHub 仓库为公开仓库，仓库访问者也能查看源码中的演示凭据；不要将这套演示账号用于正式用户或敏感数据。

## 目录结构

- `src/`：Vue 页面、组件、路由、资源及 Express 入口 `src/server.js`。
- `docs/测试集合/`：实验文档、MATLAB 资料和可手动上传的 CSV 样例。
- `.run/`：IDEA 共享运行配置。
- `dist/`、`node_modules/`：构建输出和依赖目录。
