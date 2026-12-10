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
import com.fengwanli.seckillticket.service.TicketService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.concurrent.locks.LockSupport;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    private final TicketService ticketService;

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
            // ===== 正确版本：一条 UPDATE 完成判断 + 扣减 =====
            affected = baseMapper.deductStock(dto.getTicketId(), dto.getQuantity());
            if (affected == 0) {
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
        save(order);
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
        log.info("取消订单 orderId={} 回补库存 {}", id, order.getQuantity());
    }
}