package com.fengwanli.seckillticket.service;

/**
 * Redis 库存（预扣减）。
 * <p>
 * 链路：启动时把 ticket.stock 预热进 Redis（key = stock:ticket:{id}）→
 * 下单先用 Lua 脚本原子扣 Redis → 成功后仍走数据库那条 UPDATE 兜底 →
 * 任一环节失败就把 Redis 的数字加回去。
 */
public interface RedisStockService {

    enum DeductResult {
        /** 扣减成功 */
        OK,
        /** 库存不足 */
        SOLD_OUT,
        /** key 还没预热（或 Redis 没连上），交给数据库兜底 */
        NOT_READY
    }

    /** 配置开关 app.redis-stock.enabled */
    boolean isEnabled();

    /** 把所有票的库存灌进 Redis（启动时调一次） */
    void preloadAll();

    /** 同步单张票的库存（新建票 / 数据库兜底扣完之后调） */
    void sync(Long ticketId);

    /** 查 Redis 里的库存；null = key 不存在 */
    Integer getStock(Long ticketId);

    /** Lua 原子扣减 */
    DeductResult tryDeduct(Long ticketId, int qty);

    /** 回补（取消订单 / 数据库扣减失败时用） */
    void restore(Long ticketId, int qty);
}