# Redis 预扣减 + Lua（2026-12-24）

> 对应计划：12/21–12/26（原定「主项目接 Redis」）。**只写已经跑通并实测过的部分**，没做的在最后一节列清楚。

## 为什么加这一层

原来每个下单请求都会打到 MySQL 的同一行（`ticket` 里那张票），行锁排队，并发一高就顶在数据库上。
现在的链路是：**先在 Redis 里扣，扣成功才去数据库**。Redis 单线程 + Lua 脚本，判断和扣减在一条脚本里
原子完成，挡住「库存已经没了」的那部分请求；数据库那条 `UPDATE ... WHERE stock >= ?` 仍然保留，
作为最后一道兜底。

```
POST /api/orders
  └─ RedisStockService.tryDeduct(ticketId, qty)     ← Lua：GET → 比较 → DECRBY，原子
       ├─ SOLD_OUT(0)      → 抛 3003，不碰数据库
       ├─ NOT_READY(-1/异常) → 跳过 Redis，直接走数据库（降级）
       └─ OK(1)            → UPDATE ticket SET stock = stock - ? WHERE id = ? AND stock >= ?
                              ├─ affected = 0 → restore Redis，抛 3003
                              └─ affected = 1 → 落单；落单抛异常 → restore Redis
取消订单 → DB restoreStock + Redis INCRBY
```

## 关键点

**key 设计**：`stock:ticket:{id}`，value 就是一个纯数字。
用 `StringRedisTemplate`，不用 `RedisTemplate` 默认的 JDK 序列化（存进去不是明文，`redis-cli` 看不到，排查麻烦）。

**Lua 脚本**（`src/main/resources/scripts/stock_deduct.lua`）：

```lua
local cur = redis.call('GET', KEYS[1])
if not cur then
  return -1          -- key 没预热，交给调用方走数据库
end
local stock = tonumber(cur)
local qty = tonumber(ARGV[1])
if stock < qty then
  return 0           -- 库存不足
end
redis.call('DECRBY', KEYS[1], qty)
return 1             -- 扣减成功
```

返回值约定：**1 成功 / 0 不足 / -1 未预热**。三个分支在 Java 里对应三种处理（见上图）。

**预热**：`StockPreloadRunner`（`ApplicationRunner`）在应用启动后把 `ticket.stock` 全量灌进 Redis；
新建票时 `sync()` 补 key。

**降级**：`app.redis-stock.enabled=false`（或环境变量 `REDIS_STOCK_ENABLED=false`）直接退回纯数据库链路。
Redis 连不上时 `tryDeduct` 捕获异常返回 `NOT_READY`，本次请求走数据库；扣成功后再 `sync()` 把 Redis 对齐。
预加载失败也不会让应用起不来。

**失败回补**：数据库说没库存了、或者订单没落库（事务回滚），Redis 刚才扣的那部分必须 `restore` 回去，
否则会「凭空少库存」。

## 实测（2026-12-24）

| 检查 | 结果 |
| --- | --- |
| 接口验收（原 11 项 + Redis 库存同步） | **16/16 通过** |
| 下单后 DB 库存与 Redis 库存同步扣减 | 98 → 96，两边一致 |
| 取消订单后两边同步回补 | 96 → 98 |
| 新建票后 Redis key 自动出现 | stock=30 ✅ |
| 三组压测（200 请求 / 50 并发 / 库存 100） | 见 [experiments/redis-vs-db.md](experiments/redis-vs-db.md) |
| **杀掉 Redis 进程**后下单 | 仍成功（退回数据库 98→97），取消回补 98 ✅ |

## 现状与没做的（面试别吹）

- **没有定时对账**：Redis 与数据库如果漂移，目前只能靠重启（重新预热）恢复。要做的话是定时
  `ticket` 与 Redis 对一遍，以数据库为准。
- **没有 MQ 异步落库**：现在还是同步写数据库。
- **单机 Redis 5.0.14.1**（Windows 便携版），生产一般是 6/7，也没做集群 / 主从。
- **没有压测到能体现性能优势的规模**：三组 QPS 的差异在测量噪声内，见实验文档里的说明。

## 面试可能问的三个问题

| 问 | 答 |
| --- | --- |
| 有 Redis 了，为什么还留着数据库那条 UPDATE？ | Redis 可能挂、可能没预热、可能被绕过；数据库是最后一道，两边都带条件就不会超卖 |
| 直接用 `DECR` 不行吗？ | `DECR` 本身原子，但「判断够不够」和「扣」是两步；库存 1 时两个并发都 `DECR` 会扣成负数。Lua 把两步合成一个原子脚本 |
| Redis 扣了但数据库失败怎么办？ | 立即 `restore` 加回去；如果是大范围不一致，以数据库为准重新预热（定时对账还没做） |
