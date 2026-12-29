# seckill-ticket

票务秒杀的练习项目，Spring Boot + MySQL + Redis。

在线演示：https://seckill-fengwanli.eastasia.cloudapp.azure.com
（跑在 Azure 上，应用和 Redis 一台机器，MySQL 另一台，只走内网。演示数据，库存会变。）

一开始就是想做个下单扣库存，后来发现「先查库存、再扣减」在并发下会超卖，就顺着这个问题往下做了：先压测把超卖复现出来，改成一条带条件的 UPDATE 扣库存，之后又在前面加了 Redis 预扣减。Redis 挂掉的时候能退回数据库扣减，这个也实测过。订单超时没支付会自动关单，库存再加回去。

## 超卖那次压测

库存 100，200 个请求并发抢：

| 版本 | 成功下单 | 实际卖出 | 结束后库存 |
| --- | --- | --- | --- |
| 先查后改 | 200 | 200 张 | 78（丢了 22 次扣减） |
| 原子扣减 | 100 | 100 张 | 0 |

复现脚本和细节在 [docs/experiments/oversell.md](docs/experiments/oversell.md)。加了 Redis 之后三组压测的对比在 [docs/experiments/redis-vs-db.md](docs/experiments/redis-vs-db.md)。

扣库存就这一条 SQL，判断和扣减一起交给数据库：

```sql
UPDATE ticket SET stock = stock - #{qty}
WHERE id = #{ticketId} AND stock >= #{qty}
```

影响行数是 1 才算扣成功，是 0 就是库存不足。下单时扣库存和落单在同一个事务里，取消订单时改状态和回补库存也在同一个事务里。

Redis 预扣减走 Lua 脚本，查库存、比较、扣减一步做完。后面数据库没扣成的话，Redis 里扣掉的会加回去。Redis 没起来或者出错，就直接走数据库那条路，下单不受影响。细节记在 [docs/redis-pre-deduct.md](docs/redis-pre-deduct.md)，超时关单在 [docs/order-timeout.md](docs/order-timeout.md)。

## 现在做到哪了

票档的分页、详情、新增、上下架，下单、取消、查订单，接口清单和错误码在 [docs/api-stage1.md](docs/api-stage1.md)。参数校验、统一返回体、全局异常都接上了，验收脚本是 `docs/http/stage1.http`，IDEA 里 Run All 就能跑。

还没做的：登录鉴权（JWT）、自动化测试、演示录屏。消息队列也还没接。

## 技术栈

Java 17、Spring Boot 3.5.16、MyBatis-Plus 3.5.7、MySQL 8、Redis，Maven 构建（配了阿里云镜像，中央仓库在国内经常超时）。

## 本地跑

需要 JDK 17 和 MySQL 8，先建好 `seckill_demo` 库。Redis 起不起都行，没起会自动降级走数据库。

```bash
export DB_URL="jdbc:mysql://127.0.0.1:3306/seckill_demo?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&characterEncoding=utf8"
export DB_USERNAME=root
export DB_PASSWORD=你的密码

./mvnw spring-boot:run
```

起来之后试一下：

```bash
curl http://127.0.0.1:8080/hello
curl http://127.0.0.1:8080/db/ping
curl http://127.0.0.1:8080/api/tickets
```

`/db/ping` 返回库名和表里的行数，能确认应用真的连上数据库了，不只是进程起来了。

学习笔记和 SQL 练习不在这个仓库，在 [java-roadmap](https://github.com/fengwanli-dev/java-roadmap)。
