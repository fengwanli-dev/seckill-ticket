# 阶段一接口清单（11 个）

约定：所有接口统一返回 `{code, message, data}`，`code == 0` 表示成功，非 0 见下表。

Base URL：`http://127.0.0.1:8080`

## 票务

| # | 方法 | 路径 | 说明 | 成功示例 |
| --- | --- | --- | --- | --- |
| 1 | GET | `/api/tickets?page=1&size=10&keyword=&status=1` | 分页 + 关键字 + 状态筛选 | `data.records[]`、`data.total` |
| 2 | GET | `/api/tickets/{id}` | 票详情 | `data.startTime` 等字段 |
| 3 | POST | `/api/tickets` | 新增票，`@Valid` 校验 | `data` = 新 id |
| 4 | PUT | `/api/tickets/{id}/status?status=0` | 上下架（1 在售 / 0 下架） | `data` = null |

## 订单

| # | 方法 | 路径 | 说明 | 成功示例 |
| --- | --- | --- | --- | --- |
| 5 | POST | `/api/orders` | 下单：校验状态与开抢时间 → 原子扣库存 → 落单（同一事务） | `data` = 新订单 id |
| 6 | GET | `/api/orders/{id}` | 订单详情 | `data.amount` |
| 7 | GET | `/api/orders?userId=1&page=1&size=5` | 某用户订单分页 | `data.records[]` |
| 8 | PUT | `/api/orders/{id}/cancel` | 取消待支付订单并回补库存 | `data` = null |

## 统计

| # | 方法 | 路径 | 说明 | 成功示例 |
| --- | --- | --- | --- | --- |
| 9 | GET | `/api/stats/ticket-count` | 票档总数（`IService.count()`，不写 SQL） | `data` = 9 |
| 10 | GET | `/api/stats/on-sale` | 在售票数（复用 `pageQuery` 取 `total`） | `data` = 5 |
| 11 | GET | `/api/stats/redis-stock/{ticketId}` | Redis 里的库存快照（-1 = 还没预热） | `data` = 98 |

## 业务错误码

| code | 含义 | 触发方式 |
| --- | --- | --- |
| 0 | 成功 | — |
| 1000 | 通用业务异常 | `new BizException(msg)` |
| 1001 | 参数校验失败 | `@Valid` 不通过 |
| 1500 | 未预期异常 | 兜底，不暴露堆栈 |
| 2001 | 票不存在 | `GET /api/tickets/999` |
| 2002 | status 非法 | `PUT .../status?status=9` |
| 3001 | 票已下架 | 对 `status=0` 的票下单 |
| 3002 | 未到开抢时间 | 对 `startTime` 在未来的票下单 |
| 3003 | 库存不足 | 扣减影响行数为 0 |
| 3004 | 订单不存在 | `GET /api/orders/999` |
| 3005 | 订单状态不允许取消 | 对已取消/已支付订单重复取消 |

## 订单状态

| status | 含义 | 怎么来的 |
| --- | --- | --- |
| 0 | 待支付 | 下单成功 |
| 1 | 已支付 | 预留（支付回调还没做） |
| 2 | 已取消 | `PUT /api/orders/{id}/cancel` |
| 3 | 超时关闭 | 定时任务扫到超过 30 分钟未支付（`app.order.timeout-minutes`） |

## 防超卖的关键一行

```java
@Update("UPDATE ticket SET stock = stock - #{qty} WHERE id = #{ticketId} AND stock >= #{qty}")
int deductStock(@Param("ticketId") Long ticketId, @Param("qty") int qty);
```

判断「够不够扣」和「扣减」放在同一条语句里，由数据库保证原子性；
`affected == 0` 就说明库存已经没了，直接抛 `3003`。
**不是**「先 select stock，再 update stock - 1」——那种写法在并发下必然超卖。

## 自测方式

**方式一（推荐，无需装 Postman）**：用 IDEA 打开 `docs/http/stage1.http`，点右上角
`Run All Requests in File`，11 个请求（10 个接口 + 1 个异常用例）应全部 HTTP 200。

**方式二**：`docs/postman/seckill-ticket.postman_collection.json` 导入 Postman，按 1 → 9 顺序 Run，全部绿。