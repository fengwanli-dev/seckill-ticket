# 三组压测对比：先查后改 / 纯 DB 原子扣减 / Redis 预扣减 + DB 兜底

日期：2026-12-24　环境：本机 Windows，MySQL 8.0.46，Redis 5.0.14.1，JDK 17
方式：`docs/experiments/loadtest.py --n 200 --concurrency 50`，每张票初始库存 **100**，购买数量 1。

## 数据

| 组 | 配置 | 成功下单 | 3003 库存不足 | 实际卖出 | 结束后 DB 库存 | 耗时 | QPS |
| --- | --- | --- | --- | --- | --- | --- | --- |
| A 先查后改（错误版） | `-Dexperiment.wrongway=true` | **200** | 0 | **200 张** | 80 | 2.60 s | 77.1 |
| B 纯数据库原子扣减 | `--app.redis-stock.enabled=false` | 100 | 100 | 100 张 | 0 | 1.71 s | 117.1 |
| C Redis 预扣减 + DB 兜底 | 默认配置 | 100 | 100 | 100 张 | 0 | 1.54 s | 130.1 |

## 怎么读这组数

- **A 组超卖**：库存 100，却成功下了 200 单、卖出 200 张，结束后库存还显示 80。
  这正说明「先查后改」不仅超卖，连库存数字本身都不可信（丢掉的扣减次数每次运行还不一样，
  12/10 那次是 78，这次是 80）。
- **B 组和 C 组都 0 超卖**：100 单成功、100 单被 3003 拒绝、库存正好 0。
- **C 组的价值不在「QPS 更高」**：1.54 s 对 1.71 s 的差异在这个规模上就是测量噪声（每次跑都会抖），
  **不能写成性能提升**。它的价值是：把「库存不足」的请求挡在数据库之前，并发越高越有意义；
  这个 200 请求的规模还体现不出来。要测性能得加大并发、加大库存，并固定环境。
- **A 组 QPS 低不是因为 Redis**：错误版代码里有一个 `LockSupport.parkNanos(20ms)` 在模拟「查完之后还要算别的」，
  人为放大了竞态窗口，所以耗时天然高。**A 和 B/C 的 QPS 不可比。**

## 复现

```powershell
# 1. 起 Redis（Redis 没起也能跑，会自动降级到数据库）
C:\Users\fwlzs\tools\redis\redis-server.exe C:\Users\fwlzs\tools\redis\redis.windows.conf

# 2. 三组分别用不同开关启动（都在项目目录下）
java -jar target\seckill-ticket-0.0.1-SNAPSHOT.jar                                     # C 组
java -jar target\seckill-ticket-0.0.1-SNAPSHOT.jar --app.redis-stock.enabled=false     # B 组
java -Dexperiment.wrongway=true -jar target\seckill-ticket-0.0.1-SNAPSHOT.jar          # A 组

# 3. 每组：先建一张 stock=100 的测试票，再压
python docs\experiments\loadtest.py --ticket <票 id> --n 200 --concurrency 50

# 4. 看结果
mysql --host=127.0.0.1 --user=root --password=0810 --database=seckill_demo `
  -e "SELECT stock FROM ticket WHERE id=<票 id>; SELECT COUNT(*), SUM(quantity) FROM orders WHERE ticket_id=<票 id>;"
```

> 注意：A 组的 `-Dexperiment.wrongway=true` 是 **JVM 参数，必须写在 `-jar` 前面**；
> 写成 `java -jar xxx.jar -D...` 会被当成程序参数，不生效（12/24 踩过一次）。

## 已知局限

- 每组只跑了一次，不是多轮取平均；数据用来证明「超卖能复现 / 能修掉」，不是性能基准。
- 之前的超卖实验（[oversell.md](oversell.md)）记录的是另一组数据（200 单 / 库存 78），两组数据都保留，不冲突。
