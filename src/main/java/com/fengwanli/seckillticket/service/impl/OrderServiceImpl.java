package com.fengwanli.seckillticket.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fengwanli.seckillticket.common.BizException;
import com.fengwanli.seckillticket.dto.OrderCreateDTO;
import com.fengwanli.seckillticket.entity.Order;
import com.fengwanli.seckillticket.entity.Ticket;
import com.fengwanli.seckillticket.mapper.OrderMapper;
import com.fengwanli.seckillticket.service.OrderService;
import com.fengwanli.seckillticket.service.RedisStockService;
import com.fengwanli.seckillticket.service.TicketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    private final TicketService ticketService;
    private final RedisStockService redisStockService;

    /** 超时未支付多久算超时（默认 30 分钟；测试时可改成 1） */
    @Value("${app.order.timeout-minutes:30}")
    private int timeoutMinutes;

    /** 关单任务总开关 */
    @Value("${app.order.sweep-enabled:true}")
    private boolean sweepEnabled;

    /** 实验开关：true = 跑「先查后改」的错误版本；false = 跑原子扣减的正确版本 */
    private static final boolean USE_WRONG_WAY = Boolean.parseBoolean(
            System.getProperty("experiment.wrongway", "false"));

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(OrderCreateDTO dto) {
        Ticket ticket = ticketService.detail(dto.getTicketId());
        if (ticket.getStatus() != 1) {
            throw new BizException(3001, "该票已下架");
        }
        if (ticket.getStartTime().isAfter(LocalDateTime.now())) {
            throw new BizException(3002, "还没到开抢时间");
        }

        int affected;
        boolean redisDeducted = false;
        if (USE_WRONG_WAY) {
            // ===== 错误示范：先查库存，在 Java 里判断，再写回绝对值 =====
            int stock = ticket.getStock();
            if (stock < dto.getQuantity()) {
                throw new BizException(3003, "库存不足");
            }
            // 模拟真实业务里「查完之后还要做点别的」的耗时，放大竞态窗口
            LockSupport.parkNanos(20_000_000L);
            affected = baseMapper.setStock(dto.getTicketId(), stock - dto.getQuantity());
        } else {
            // ===== 正确版本第一步：Redis 预扣减（Lua 原子）=====
            if (redisStockService.isEnabled()) {
                RedisStockService.DeductResult r =
                        redisStockService.tryDeduct(dto.getTicketId(), dto.getQuantity());
                if (r == RedisStockService.DeductResult.SOLD_OUT) {
                    throw new BizException(3003, "库存不足");
                }
                redisDeducted = (r == RedisStockService.DeductResult.OK);
            }
            // ===== 正确版本第二步：一条 UPDATE 兜底（数据库永远说最后一句话）=====
            affected = baseMapper.deductStock(dto.getTicketId(), dto.getQuantity());
            if (affected == 0) {
                // 数据库说没库存了：Redis 刚才扣的必须加回去，不然会凭空少库存
                if (redisDeducted) {
                    redisStockService.restore(dto.getTicketId(), dto.getQuantity());
                }
                throw new BizException(3003, "库存不足");
            }
        }
        if (affected == 0) {
            throw new BizException(3003, "库存不足");
        }

        Order order = new Order();
        order.setUserId(dto.getUserId());
        order.setTicketId(dto.getTicketId());
        order.setQuantity(dto.getQuantity());
        order.setAmount(ticket.getPrice().multiply(BigDecimal.valueOf(dto.getQuantity())));
        order.setStatus(0);
        order.setCreatedAt(LocalDateTime.now());
        try {
            save(order);
        } catch (RuntimeException e) {
            // 订单没落库 → 事务回滚，Redis 也要退回去
            if (redisDeducted) {
                redisStockService.restore(dto.getTicketId(), dto.getQuantity());
            }
            throw e;
        }
        if (redisStockService.isEnabled() && !redisDeducted) {
            // 这次是「key 没预热 / Redis 挂了」走数据库兜底的，顺手把 Redis 对齐
            redisStockService.sync(dto.getTicketId());
        }
        return order.getId();
    }

    @Override
    public Order detail(Long id) {
        Order o = getById(id);
        if (o == null) {
            throw new BizException(3004, "订单不存在: " + id);
        }
        return o;
    }

    @Override
    public Page<Order> pageByUser(Long userId, int page, int size) {
        LambdaQueryWrapper<Order> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Order::getUserId, userId).orderByDesc(Order::getId);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        Order order = detail(id);
        if (order.getStatus() != 0) {
            throw new BizException(3005, "只有待支付的订单能取消，当前状态=" + order.getStatus());
        }
        order.setStatus(2);
        updateById(order);
        baseMapper.restoreStock(order.getTicketId(), order.getQuantity());
        redisStockService.restore(order.getTicketId(), order.getQuantity());
        log.info("取消订单 orderId={} 回补库存 {}", id, order.getQuantity());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int closeExpiredOrders() {
        if (!sweepEnabled) {
            return 0;
        }
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(timeoutMinutes);
        LambdaQueryWrapper<Order> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Order::getStatus, 0)
               .le(Order::getCreatedAt, deadline)
               .last("LIMIT 200");
        List<Order> expired = list(wrapper);
        int closed = 0;
        for (Order o : expired) {
            // 条件更新：只有还是待支付（status=0）才改得动，重复/并发执行只会成功一次
            int affected = baseMapper.closeOrder(o.getId());
            if (affected == 1) {
                baseMapper.restoreStock(o.getTicketId(), o.getQuantity());
                redisStockService.restore(o.getTicketId(), o.getQuantity());
                closed++;
            }
        }
        if (closed > 0) {
            log.info("超时关单：本次关闭 {} 单（超时阈值 {} 分钟）", closed, timeoutMinutes);
        }
        return closed;
    }
}