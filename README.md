# 青禾咖啡点餐配送系统

毕业设计开发工程，采用 Spring Boot 后端、Vue 管理后台和原生微信小程序。已实现身份认证、商品目录、收货地址、购物车、演示结算、配送闭环、评价留言、经营统计和外部 AI 咖啡问答。

## 当前状态

- 后端：Spring Boot 3.5.7 / Java 21，JWT、商品、交易、评价留言、统计和 AI 接口。
- 管理端：Vue 3.5.47 / Vite 6.4.6，登录守卫、分类、商品规格、轮播和订单配送管理，连接真实后端 API。
- 小程序：十二个页面、Vant Weapp 1.11.7，商品浏览、购物车、地址、演示结算、订单查询与确认收货；通过 Node 适配器验证真实 API，仍需微信开发者工具编译。
- 数据库：12 张 InnoDB 表、3 个分类、8 个商品、35 个规格、2 条轮播配置、3 个演示账号。
- 微信真实登录代码已实现，待配置 AppID/AppSecret 验收；开发环境提供固定测试用户登录。真实微信支付未接入；智谱免费模型问答已通过真实调用。

## 环境与目录

需要 JDK 21、Maven 3.9、支持 Vite 6 的 Node LTS、MySQL 8.0.16 及以上、微信开发者工具。当前开发机使用 MySQL 8.0.46 和 Node 24.12.0。MySQL 最低版本要求来自实际 CHECK 约束支持。

```text
backend/        后端源代码与配置示例
admin-web/      管理后台，默认 http://127.0.0.1:5173
miniprogram/    微信开发者工具导入目录
sql/            空库建表、种子及后续增量脚本
scripts/        数据库验证脚本
docs/           需求、接口、数据库、环境与阶段记录
.local/         本机凭证与临时工具，已忽略，不可提交
```

## 数据库准备

本机已创建 `coffee_ordering` 并导入数据，不要重复运行基线脚本。应用连接使用 `coffee_app@127.0.0.1`，仅有该库 SELECT、INSERT、UPDATE、DELETE 权限；建库权限和 root 凭证不交给应用。

新环境中先检查不存在同名数据库，再由有建库权限的账号执行。下面命令在工程根目录运行；`-p` 会交互询问密码，避免密码出现在命令行。

```powershell
mysql -h 127.0.0.1 -P 3306 -u root -p --default-character-set=utf8mb4 -e 'source sql/schema.sql'
mysql -h 127.0.0.1 -P 3306 -u root -p --default-character-set=utf8mb4 -e 'source sql/seed.sql'
```

再创建专用应用账号并授予该库读写权限，凭证只写本地配置或环境变量。SQL 不包含 DROP，已存在同名库时停止，不覆盖已有数据库。遇到错误先查明原因，不用删库重建代替修复。

种子管理员名为 `admin`，开发演示初始口令为 `CoffeeDev2026!`，数据库仅保存 BCrypt 散列；该公开演示口令不可用于生产。两个微信测试身份为 `dev_user_a`、`dev_user_b`，不是实际微信账号。

## 启动后端

在 `backend` 目录复制 `application-local.example.yml` 为 `application-local.yml` 并填写数据库凭证。当前开发机已配置，无须重复复制。该文件相对工作目录加载，启动时必须先进入 `backend`。

```powershell
cd backend
$env:JAVA_HOME = 'D:\Java\IntelliJ IDEA 2025.2.6.3\jbr'
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
mvn '-Dfile.encoding=UTF-8' clean package
java '-Dfile.encoding=UTF-8' -jar target/coffee-ordering-0.1.0-SNAPSHOT.jar
```

也可使用 `./scripts/run-dev.ps1 -JavaHome 'D:\Java\IntelliJ IDEA 2025.2.6.3\jbr'`。上面路径是本机 IDEA 附带的完整 JetBrains JDK 21.0.9，含 javac；新机器可替换为独立安装的 JDK 21。本机系统 JAVA_HOME 仍指向 JDK 17，因此启动前必须按示例设置当前终端，或显式传入脚本参数；IDEA 项目 SDK、Maven 导入与运行 JDK 均选择 21。Maven 若使用本机项目缓存，可额外传入 `-Dmaven.repo.local=../.local/m2`；验证记录使用的缓存位于工程 `.local/m2`。推荐将含等号或特殊字符的 Maven 参数整体加引号。

可通过环境变量覆盖 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`、`SERVER_PORT`、`CORS_ALLOWED_ORIGINS`。不要把账号密码嵌入 JDBC URL。数据库不可用时进程仍可启动，`/api/health/ready` 返回 503。

```powershell
Invoke-RestMethod http://127.0.0.1:8080/api/health
Invoke-RestMethod http://127.0.0.1:8080/api/health/ready
```

## 启动管理后台

```powershell
cd admin-web
npm ci
npm run dev
```

访问 [门店工作台](http://127.0.0.1:5173/overview)。登录后可管理分类、商品/规格、轮播、配送订单与评价留言，并查看统计。Vite 通过 `/api` 与 `/media` 代理请求后端；生产部署需使用 Nginx 等反向代理。若后端改端口，在 `.env.local` 配置 `API_PROXY_TARGET`，然后重启 Vite。

`npm run build` 生成 `dist/`。`npm run preview` 仅预览静态构建，不提供 `/api` 代理。

## 导入微信小程序

```powershell
cd miniprogram
npm ci
npm run check
```

1. 在微信开发者工具导入 `miniprogram` 目录。`touristappid` 是临时配置；请使用测试号或自己的 AppID，个人工具配置不要提交。
2. 点击“工具 → 构建 npm”，确认生成 `miniprogram_npm/@vant/weapp`，再编译。
3. 开发工具本地联调时可在项目本地设置临时关闭合法域名校验；仓库配置仍保持 `urlCheck: true`。
4. `config/env.js` 默认请求 `http://127.0.0.1:8080/api`，只适用于同一台电脑的开发工具。真机请改为可访问的服务地址并检查网络与域名限制；正式版使用已配置的 HTTPS 合法域名。
5. 首页展示后端连接、真实商品分类、推荐商品和新品；点餐页支持搜索与分类筛选；详情页展示规格选项和价格预览。

`npm run check` 校验 JS/JSON、页面文件和组件依赖。`node scripts/verify-connection.cjs` 验证首页、搜索、详情规格和开发登录；`node scripts/verify-commerce.cjs` 验证地址、购物车和结算预览，并清理临时地址/购物车记录。两个脚本通过 Node 的 wx.request 适配器访问真实 API，不能替代微信开发者工具编译或真机测试。当前本机未找到开发者工具，相关验收尚未完成。

## 验证与文档

```powershell
# backend 目录
mvn '-Dfile.encoding=UTF-8' test
# admin-web 目录
npm run build
# miniprogram 目录
npm run check
node scripts/verify-connection.cjs
node scripts/verify-commerce.cjs
# 工程根目录，本机 mysql 路径不在 PATH 时显式传入
./scripts/verify-database.ps1 -MySql 'D:\Mysql\bin\mysql.exe'
```

数据库验证使用被忽略的 `.local/mysql-app.cnf`。新机器需自行配置，脚本在事务内尝试非法写入后校验回滚，不修改演示库存或留下地址。

- [环境检查记录](docs/环境检查记录.md)
- [需求与业务规则](docs/需求与业务规则.md)
- [接口约定](docs/接口约定.md)
- [数据库设计](docs/数据库设计.md)
- [阶段验收记录](docs/阶段验收记录.md)
- [第二阶段开发与验收](docs/第二阶段开发与验收.md)
- [第三阶段开发与验收](docs/第三阶段开发与验收.md)

管理员登录演示账号为 `admin`，初始密码见上文种子说明。开发环境的固定测试登录映射到 `dev_user_a`，请求方不能指定用户编号或角色。生产部署需提供至少 32 字节随机 `JWT_SECRET`，并关闭开发登录。

真实数据库集成测试默认跳过；在 `backend` 目录显式设置 `COFFEE_DB_TESTS=true` 后再运行 `mvn test`，可执行针对本机 MySQL 的集成测试。切勿将该配置指向生产库。

下单采用演示结算，提交后直接进入“待制作”，不会产生真实支付。阶段范围和微信端验收限制见第三阶段开发与验收记录。

Git 仓库位于本工程根目录，默认分支为 `main`，远程名为 `origin`。项目只纳入源代码、依赖锁文件、SQL、说明文档与验收截图；本地凭证、上传文件、构建产物和依赖目录均被忽略。

## 第四阶段：评价、留言、统计与咖啡助手

管理端新增 `/feedback`、`/statistics`；小程序“我的”可进入留言、咖啡助手，已完成订单详情可评价，商品详情显示公开评价。经营统计注明演示结算口径；AI 使用智谱免费 `glm-4-flash-250414`，真实调用已通过。配置见 [AI配置说明](docs/AI配置说明.md)，交付范围及限制见 [第四阶段开发与验收](docs/第四阶段开发与验收.md)。

本次 `verify` 后端35项测试通过，管理端构建通过；微信开发者工具编译和真实微信登录仍待验收。AI为单轮辅助问答，失败不影响下单。

## 第五阶段：综合验收与交付

本地隔离库上的35项后端测试、打包JAR的prod验收、静态管理端浏览器回归与SQL恢复演练完成。修复列表完整收货信息暴露与订单时间偏移；生产配置和不带测试用户的初始化脚本、交付包生成脚本均已提供。

- [第五阶段开发与验收](docs/第五阶段开发与验收.md)
- [部署与备份恢复](docs/部署与备份恢复.md)
- [用户操作说明](docs/用户操作说明.md)
- [功能测试用例](docs/功能测试用例.md)
- [答辩演示脚本](docs/答辩演示脚本.md)
- [系统架构与关系图](docs/系统架构与关系图.md)
- [已知限制](docs/已知限制.md)

`./scripts/package-release.ps1` 生成含源码、SQL、文档、后端JAR与前端静态文件的本地ZIP及逐文件SHA256清单，排除凭证、依赖目录和运行数据。微信真实身份、工具编译、真机及公网部署仍待验收。
