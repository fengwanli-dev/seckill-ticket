# seckill-ticket

票务秒杀练习，Spring Boot + MySQL + Redis。部署在 Azure 上：https://seckill-fengwanli.eastasia.cloudapp.azure.com

本来只是下单扣个库存。压测才发现先查库存再扣减会超卖：库存 100，200 个并发抢，卖出去 200 张，库存还剩 78。后来改成一条带条件的 UPDATE，判断和扣减一起交给数据库，正好卖 100 张，库存归零。

```sql
UPDATE ticket SET stock = stock - #{qty}
WHERE id = #{ticketId} AND stock >= #{qty}
```

之后又加了 Redis 预扣减（Lua 脚本），Redis 挂了就退回数据库扣减，停掉 Redis 实测过，下单没受影响。订单超时没付款会自动取消，库存加回去。

实验过程和数据都在 docs 里：[超卖实验](docs/experiments/oversell.md)、[Redis 和纯数据库的压测对比](docs/experiments/redis-vs-db.md)、[Redis 预扣减](docs/redis-pre-deduct.md)、[超时关单](docs/order-timeout.md)。接口清单在 [docs/api-stage1.md](docs/api-stage1.md)。

登录、自动化测试还没做。

## 本地跑

JDK 17、MySQL 8，先建 `seckill_demo` 库。Redis 不起也能跑，会走数据库。

```bash
export DB_USERNAME=root
export DB_PASSWORD=你的密码
./mvnw spring-boot:run
```

然后 curl 一下 `/hello` 和 `/db/ping`，后者能返回库名和行数，说明真连上数据库了。
