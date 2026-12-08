# seckill-ticket · 票务秒杀系统

2027 春招投递用的主项目。目标是一个能跑、能讲、有数据支撑的票务下单系统：
先故意做出超卖，用压测复现，再逐步修掉，每一步都留下压测对比。

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 / JDK | Java 17（Temurin） |
| 框架 | Spring Boot 3.5.16 |
| 持久层 | MyBatis-Plus 3.5.19 |
| 数据库 | MySQL 8.0 |
| 构建 | Maven（阿里云镜像） |

## 当前进度

- [x] 工程骨架：Spring Boot 3.5.16 + MyBatis-Plus，数据源接入 `seckill_demo`
- [x] 健康检查：`GET /hello`、`GET /db/ping`
- [ ] 分层骨架（Controller / Service / Mapper）+ 统一返回体 + 全局异常
- [ ] 票务查询接口（分页 / 详情 / 上下架）
- [ ] 下单接口（库存校验 + 事务）
- [ ] 压测复现超卖 → 修复 → 对比数据
- [ ] Docker Compose 部署 + README 完整版 + 3 分钟录屏

## 本地运行

前置：JDK 17、MySQL 8 已启动，库 `seckill_demo` 已导入 `schema.sql`。

```bash
# 1. 配置数据库（默认值仅用于本机开发，可用环境变量覆盖）
export DB_URL="jdbc:mysql://127.0.0.1:3306/seckill_demo?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
export DB_USERNAME=root
export DB_PASSWORD=你的密码

# 2. 启动
./mvnw spring-boot:run

# 3. 验证
curl http://127.0.0.1:8080/hello
curl http://127.0.0.1:8080/db/ping
```

`/db/ping` 返回库名与关键表行数，用来确认「应用 → 连接池 → MySQL」这条链路是通的：

```json
{"selectOne":1,"database":"seckill_demo","ticketRows":6,"orderRows":12}
```

## 目录结构

```
src/main/java/com/fengwanli/seckillticket/
├── SeckillTicketApplication.java   启动类
└── controller/                     接口层
src/main/resources/
└── application.yml                 配置（数据源走环境变量）
```

## 说明

- 数据库账号密码通过 `${DB_PASSWORD:默认值}` 注入，仓库里不出现生产密码。
- 本仓库只放项目代码；SQL 练习与学习笔记在 [java-roadmap](https://github.com/fengwanli-dev/java-roadmap)。