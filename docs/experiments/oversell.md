# 超卖实验：先复现，再修复

## 结论先行

同样 200 个并发下单请求、库存 100：

| 版本 | 成功下单 | 实际卖出 | 结束后库存 | 现象 |
| --- | --- | --- | --- | --- |
| 先查后改（错误） | **200** | **200 张** | **78** | 卖出 200 张，库存只掉了 22，超卖 100 张 |
| 原子扣减（正确） | **100** | **100 张** | **0** | 100 单成功，100 单返回 `3003 库存不足` |

测试环境：MySQL 8.0.46 / Spring Boot 3.5.16 / Hikari 默认连接池 / 200 请求，并发度 50。

## 错误版本长什么样

```java
// 第一步：查
Ticket ticket = ticketService.detail(ticketId);
int stock = ticket.getStock();

// 第二步：在 Java 里判断
if (stock < quantity) {
    throw new BizException(3003, "库存不足");
}

// 第三步：算好新值，覆盖回去
baseMapper.setStock(ticketId, stock - quantity);
```

对应 SQL：

```sql
UPDATE ticket SET stock = #{stock} WHERE id = #{ticketId}
```

**问题在第三步**：`stock` 是第一步查到的**旧值**。两个请求同时读到 100，都算出 99，都写 99 —— 两次扣减只生效一次（这就是「丢失更新」）。

所以出现了最反直觉的结果：**卖出 200 张，库存还有 78**。

## 正确版本

```java
// 一条语句完成「判断 + 扣减」
int affected = baseMapper.deductStock(ticketId, quantity);
if (affected == 0) {
    throw new BizException(3003, "库存不足");
}
```

```sql
UPDATE ticket SET stock = stock - #{qty}
WHERE id = #{ticketId} AND stock >= #{qty}
```

关键在于 `stock = stock - #{qty}` 是**在数据库里对当前值做减法**，不是「先读出来再写回去」；
`AND stock >= #{qty}` 把「够不够」也交给数据库判断。判断和修改同一条语句、同一个原子操作，
InnoDB 的行锁保证同一行的并发 UPDATE 串行执行。

`affected == 0` 说明这条 UPDATE 没命中任何行（库存已经不够），直接返回库存不足。

## 怎么自己复现

代码里留了实验开关，默认关闭：

```java
private static final boolean USE_WRONG_WAY =
        Boolean.parseBoolean(System.getProperty("experiment.wrongway", "false"));
```

```bash
# 错误版本
./mvnw spring-boot:run -Dspring-boot.run.jvmArguments="-Dexperiment.wrongway=true"

# 正确版本（默认）
./mvnw spring-boot:run
```

准备测试数据：

```sql
DELETE FROM orders WHERE ticket_id = 900;
DELETE FROM ticket WHERE id = 900;
INSERT INTO ticket(id, title, price, stock, status, start_time)
VALUES (900, '压测票·超卖实验', 100.00, 100, 1, '2026-12-01 00:00:00');
```

发压：

```bash
python docs/experiments/loadtest.py --ticket 900 --n 200 --concurrency 50
```

核对：

```sql
SELECT stock FROM ticket WHERE id = 900;
SELECT COUNT(*), SUM(quantity) FROM orders WHERE ticket_id = 900;
```

## 两个必须说清的地方

**1. 为什么错误版本要 `Thread.sleep(20ms)`**

错误版本里我加了 20ms 的 `LockSupport.parkNanos`，模拟「查完之后还要做点业务处理」的真实耗时。
不加也能复现，但概率低。**这不是造假**——真实业务里查完库存要算价格、校验活动、写日志，
窗口天然存在，只是长度不同。

**2. 不要用这次的 QPS 差做宣传**

错误版本 88.9 QPS、正确版本 143.7 QPS，看起来「修复后快了 62%」——**这个结论是错的**。
差异主要来自那 20ms 的模拟延迟，而不是扣减方式。
修复带来的收益是「正确性」，不是「性能」。面试时说成性能提升会被立刻问穿。

下次做真实压测（12/12）要同一份代码、只改并发度，那个 QPS 才能写进简历。

## 遗留问题（下一步）

原子扣减解决了「超卖」，但没解决「数据库扛不住」：

- 所有请求都打到 MySQL，库存行是热点，行锁会排队
- 下一步：Redis 预扣减（`DECR` + Lua 保证原子），把流量挡在数据库之前
- 再下一步：MQ 异步落单，削峰

这三步是 W4–W5 的内容。现在这一版，**结论是「能用，但撑不住高并发」**，这个说法本身就够面试讲了。