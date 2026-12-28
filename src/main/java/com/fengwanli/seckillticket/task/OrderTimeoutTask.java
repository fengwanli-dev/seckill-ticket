package com.fengwanli.seckillticket.task;

import com.fengwanli.seckillticket.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 超时关单定时任务：每 30 秒扫一次「待支付且超过 30 分钟」的订单。
 * 用 fixedDelay（上次跑完再等 30 秒），不会在上一次没跑完时叠加执行。
 * 真实生产更常用 MQ 延迟队列（TTL + 死信）或 Redis ZSet，这里先用最省事的扫表，
 * 并把这个取舍讲清楚（见 docs/order-timeout.md）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderTimeoutTask {

    private final OrderService orderService;

    @Scheduled(fixedDelayString = "${app.order.sweep-interval-ms:30000}")
    public void sweep() {
        try {
            orderService.closeExpiredOrders();
        } catch (Exception e) {
            log.warn("超时关单任务执行失败: {}", e.toString());
        }
    }
}