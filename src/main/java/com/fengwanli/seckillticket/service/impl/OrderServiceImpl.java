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

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderServiceImpl extends ServiceImpl<OrderMapper, Order> implements OrderService {

    private final TicketService ticketService;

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

        // 关键：一条 UPDATE 完成「判断 + 扣减」，靠 WHERE stock >= qty 兜底
        int affected = baseMapper.deductStock(dto.getTicketId(), dto.getQuantity());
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

        log.info("下单成功 orderId={} ticketId={} qty={} 剩余库存={}",
                order.getId(), dto.getTicketId(), dto.getQuantity(), ticket.getStock() - dto.getQuantity());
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
        // 先改状态再回补库存：两步在同一个事务里，要么都成功要么都回滚
        order.setStatus(2);
        updateById(order);
        baseMapper.restoreStock(order.getTicketId(), order.getQuantity());
        log.info("取消订单 orderId={} 回补库存 {}", id, order.getQuantity());
    }
}