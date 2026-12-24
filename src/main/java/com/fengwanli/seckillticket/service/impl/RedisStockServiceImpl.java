package com.fengwanli.seckillticket.service.impl;

import com.fengwanli.seckillticket.entity.Ticket;
import com.fengwanli.seckillticket.mapper.TicketMapper;
import com.fengwanli.seckillticket.service.RedisStockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

/**
 * Redis 库存实现。
 * <p>
 * 用 StringRedisTemplate（value 就是纯字符串，序列化不用操心），
 * 扣减用 Lua 脚本：判断够不够 + DECRBY 在 Redis 里一次执行完，中间不会被打断。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RedisStockServiceImpl implements RedisStockService {

    private static final String KEY_PREFIX = "stock:ticket:";

    private final StringRedisTemplate redis;
    private final TicketMapper ticketMapper;

    @Value("${app.redis-stock.enabled:true}")
    private boolean enabled;

    private static final DefaultRedisScript<Long> DEDUCT_SCRIPT;

    static {
        DEDUCT_SCRIPT = new DefaultRedisScript<>();
        DEDUCT_SCRIPT.setLocation(new ClassPathResource("scripts/stock_deduct.lua"));
        DEDUCT_SCRIPT.setResultType(Long.class);
    }

    private String key(Long ticketId) {
        return KEY_PREFIX + ticketId;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void preloadAll() {
        if (!enabled) {
            log.info("redis stock disabled, skip preload");
            return;
        }
        try {
            List<Ticket> tickets = ticketMapper.selectList(null);
            for (Ticket t : tickets) {
                redis.opsForValue().set(key(t.getId()), String.valueOf(t.getStock()));
            }
            log.info("redis stock preloaded: {} ticket(s)", tickets.size());
        } catch (Exception e) {
            // Redis 没起也不让应用启动失败：下单会走数据库兜底
            log.warn("redis stock preload failed, fallback to database: {}", e.toString());
        }
    }

    @Override
    public void sync(Long ticketId) {
        if (!enabled) {
            return;
        }
        try {
            Ticket t = ticketMapper.selectById(ticketId);
            if (t != null) {
                redis.opsForValue().set(key(ticketId), String.valueOf(t.getStock()));
            }
        } catch (Exception e) {
            log.warn("redis stock sync failed ticketId={}: {}", ticketId, e.toString());
        }
    }

    @Override
    public Integer getStock(Long ticketId) {
        try {
            String v = redis.opsForValue().get(key(ticketId));
            return v == null ? null : Integer.valueOf(v);
        } catch (Exception e) {
            log.warn("redis stock read failed ticketId={}: {}", ticketId, e.toString());
            return null;
        }
    }

    @Override
    public DeductResult tryDeduct(Long ticketId, int qty) {
        try {
            Long r = redis.execute(DEDUCT_SCRIPT, Collections.singletonList(key(ticketId)),
                    String.valueOf(qty));
            if (r == null) {
                return DeductResult.NOT_READY;
            }
            if (r == 1L) {
                return DeductResult.OK;
            }
            if (r == 0L) {
                return DeductResult.SOLD_OUT;
            }
            return DeductResult.NOT_READY;   // -1：key 没预热
        } catch (Exception e) {
            log.warn("redis pre-deduct failed, fallback to database. ticketId={} err={}",
                    ticketId, e.toString());
            return DeductResult.NOT_READY;
        }
    }

    @Override
    public void restore(Long ticketId, int qty) {
        if (!enabled) {
            return;
        }
        try {
            redis.opsForValue().increment(key(ticketId), qty);
        } catch (Exception e) {
            log.warn("redis stock restore failed ticketId={}: {}", ticketId, e.toString());
        }
    }
}