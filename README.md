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
| 缓存 | Redis 5.0（Lua 脚本预扣减库存，挂掉自动降级到数据库） |
| 构建 | Maven（阿里云镜像） |

## 当前进度

- [x] 工程骨架：Spring Boot 3.5.16 + MyBatis-Plus 3.5.7，数据源接入 `seckill_demo`
- [x] 健康检查：`GET /hello`、`GET /db/ping`
- [x] 分层骨架（Controller / Service / Mapper）+ 统一返回体 + 全局异常
- [x] 10 个接口：票务分页/详情/新增/上下架、下单/订单详情/用户订单/取消回补、票档总数/在售票数
- [x] 参数校验 `@Valid` + 业务错误码表（见 `docs/api-stage1.md`）
- [x] 一键验收脚本：`docs/http/stage1.http`（IDEA HTTP Client，Run All 即可）
- [x] Postman 集合：`docs/postman/seckill-ticket.postman_collection.json`
- [x] 压测复现超卖 → 修复 → 对比数据（[docs/experiments/oversell.md](docs/experiments/oversell.md)）
- [x] Redis 预扣减：启动预热 + Lua 原子扣减 + 数据库兜底 + 失败回补（[docs/redis-pre-deduct.md](docs/redis-pre-deduct.md)）
- [x] 三组压测对比：先查后改 / 纯 DB 原子 / Redis+DB（[docs/experiments/redis-vs-db.md](docs/experiments/redis-vs-db.md)）
- [x] 降级实测：Redis 停掉后下单自动退回数据库，仍 0 超卖
- [x] 超时未支付自动关单：@Scheduled 扫表 + 条件更新幂等 + 回补库存（[docs/order-timeout.md](docs/order-timeout.md)）
- [ ] Docker Compose 部署 + 3 分钟录屏

接口清单与错误码：[docs/api-stage1.md](docs/api-stage1.md)

## 超卖实验（核心数据）

库存 100、200 并发、并发度 50：

| 版本 | 成功下单 | 实际卖出 | 结束后库存 |
| --- | --- | --- | --- |
| 先查后改 | 200 | 200 张 | 78（丢了 22 次扣减） |
| 原子扣减 | 100 | 100 张 | 0 |

细节、复现步骤、以及「为什么不能用这次 QPS 差做宣传」都写在
[docs/experiments/oversell.md](docs/experiments/oversell.md)。

## 本地运行

前置：JDK 17、MySQL 8 已启动，库 `seckill_demo` 已导入 `schema.sql`；
Redis 建议起一下（没起也能跑，会自动降级到纯数据库链路）。

```bash
# 0. 起 Redis（Windows 便携版；没起也能跑，下单会自动降级走数据库）
C:\Users\fwlzs\tools\redis\redis-server.exe C:\Users\fwlzs\tools\redis\redis.windows.conf

# 1. 配置数据库（默认值仅用于本机开发，可用环境变量覆盖）
export DB_URL="jdbc:mysql://127.0.0.1:3306/seckill_demo?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
export DB_USERNAME=root
export DB_PASSWORD=你的密码

# 2. 启动（Redis 预扣减默认开启；加 --app.redis-stock.enabled=false 可关掉）
./mvnw spring-boot:run

# 3. 验证
curl http://127.0.0.1:8080/hello
curl http://127.0.0.1:8080/db/ping
curl http://127.0.0.1:8080/api/stats/redis-stock/1
```

`/db/ping` 返回库名与关键表行数，用来确认「应用 → 连接池 → MySQL」这条链路是通的：

```json
{"selectOne":1,"database":"seckill_demo","ticketRows":6,"orderRows":12}
```

## 目录结构

```
src/main/java/com/fengwanli/seckillticket/
├── SeckillTicketApplication.java   启动类
├── common/                         Result / BizException / GlobalExceptionHandler
├── config/                         MyBatis-Plus 分页插件 + MapperScan + Redis 库存预热 Runner
├── controller/                     TicketController / OrderController / StatsController / HelloController
├── task/                           OrderTimeoutTask 超时关单定时任务
├── dto/                            TicketCreateDTO / OrderCreateDTO（带校验注解）
├── entity/                         Ticket / Order
├── mapper/                         TicketMapper / OrderMapper（含原子扣减 SQL）
└── service/                        TicketService / OrderService / RedisStockService + impl
src/main/resources/
├── application.yml                 配置（数据源、Redis 走环境变量）
└── scripts/stock_deduct.lua        Redis 原子扣减脚本（判断 + DECRBY）
docs/
├── api-stage1.md                   11 个接口清单 + 错误码
├── redis-pre-deduct.md             Redis 预扣减设计、降级、面试问答
├── order-timeout.md                超时关单：扫表方案、幂等、三种方案对比
├── http/stage1.http                一键验收脚本（IDEA HTTP Client）
├── experiments/                    超卖实验 + 三组压测对比 + loadtest.py
└── postman/                        Postman 集合
```

## 关键设计

**防超卖**：扣库存不是「先查再改」，而是一条带条件的 UPDATE：

```sql
UPDATE ticket SET stock = stock - #{qty} WHERE id = #{ticketId} AND stock >= #{qty}
```

影响行数为 1 才算扣成功，为 0 直接返回「库存不足」。判断与扣减交给数据库原子完成，并发下不会超卖。

**事务**：下单 = 扣库存 + 落单，同一事务；取消 = 改状态 + 回补库存，同一事务。任一失败整体回滚。

**Redis 预扣减**：下单先走 Redis 的 Lua 脚本（`GET` → 比较 → `DECRBY`，原子），成功后再走上面那条
`UPDATE` 兜底；数据库扣不动就把 Redis 加回去。Redis 没起或出错时自动退回数据库链路。
细节、降级开关和面试问答见 [docs/redis-pre-deduct.md](docs/redis-pre-deduct.md)。

## 说明

- 数据库账号密码通过 `${DB_PASSWORD:默认值}` 注入，仓库里不出现生产密码。
- 本仓库只放项目代码；SQL 练习与学习笔记在 [java-roadmap](https://github.com/fengwanli-dev/java-roadmap)。