# 掌上新闻 mobile-news

手机版新闻浏览与发布系统（Spring Boot 3 + SQLite），页面仿主流新闻门户手机版：
红色主题站头、横向滑动分类标签、焦点大图、头条标签、缩略图列表、悬浮客服按钮。

## 技术栈

- Java 17 + Spring Boot 3.3.5（Web + JDBC）
- SQLite（`org.xerial:sqlite-jdbc`），数据库文件：`data/news.db`（自动创建）
- 前端：原生 HTML/CSS/JS（手机比例 420px 居中，桌面访问同样呈现手机版式）

## 页面

| 页面 | 地址 | 说明 |
|---|---|---|
| 首页 | http://localhost:8080/ | 分类标签、焦点图、头条、新闻列表（上拉/点击加载更多） |
| 详情 | /detail.html?id=1 | 正文页（自动统计阅读量） |
| 发布 | /upload.html | 上传新闻（标题/分类/来源/封面图/正文/设为头条） |
| 搜索 | /search.html | 关键词搜索 |
| 管理 | /admin.html | **后台管理系统**（数据看板 / 新闻管理 / 发布） |

## REST API

- `GET /api/categories` — 分类列表
- `GET /api/news?category=人民日报&keyword=xx&page=1&size=10` — 分页列表（支持关键词搜索，返回 `total` 总数 + 焦点图）
- `GET /api/news/{id}` — 详情（阅读量 +1）
- `POST /api/news` — 发布（multipart：title/category/author/content/isTop/cover）
- `PUT /api/news/{id}` — 编辑（multipart，字段同发布，cover 可选，不传保留原封面）
- `PUT /api/news/{id}/top?isTop=1` — 设置/取消头条
- `DELETE /api/news/{id}` — 删除
- `GET /api/stats` — 后台看板统计（总数/阅读量/分类分布/近 7 天趋势/Top5）

## 后台管理系统（/admin.html）

桌面版后台，包含三个模块：

- **数据看板**：新闻总数、总阅读量、头条数、图文数、今日新增；近 7 天发布趋势柱图、分类分布、阅读量 Top5、最新发布
- **新闻管理**：关键词搜索（标题/正文/来源）+ 分类筛选 + 分页表格；编辑（弹窗）、设/取消头条、删除
- **发布新闻**：标题/分类（支持新分类）/来源/封面图/正文/设头条

## 构建与运行

```bash
mvn package
java -jar target/mobile-news-1.0.0.jar
```

或 Windows 下直接双击 `start.cmd`（需先完成 `mvn package`）。

- 上传的封面图保存在 `uploads/`，通过 `/uploads/**` 访问
- 首次启动自动建表并写入 8 条示例新闻

## 部署说明（数据目录）

数据库（`data/news.db`）和上传目录（`uploads/`）的位置在启动时统一解析为**绝对路径**并自动创建，不受启动时工作目录影响。数据根目录按以下优先级确定：

1. 环境变量 `MOBILE_NEWS_HOME`（推荐部署时使用，如 `D:\apps\mobile-news`）
2. JVM 参数 `-Dapp.home=...`
3. 默认：进程工作目录（即在哪里执行 `java -jar`，数据就在哪里）

启动日志会打印实际生效的数据根目录（`数据根目录: ...`）。

```bash
# 示例：把 jar 放到任意目录，数据固定存放
export MOBILE_NEWS_HOME=/opt/mobile-news
java -jar mobile-news-1.0.0.jar --server.port=8080
```
