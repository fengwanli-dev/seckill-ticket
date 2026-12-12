package com.fengwanli.seckillticket.controller;

import com.fengwanli.seckillticket.common.Result;
import com.fengwanli.seckillticket.service.TicketService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 统计接口：给前端首页的「总票档数 / 在售票数」两个数字用。
 * <p>
 * count() 来自 MyBatis-Plus 的 IService，不用自己写 SQL；
 * on-sale 直接复用 TicketService.pageQuery，只取它的 total。
 */
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final TicketService ticketService;

    /** 票档总数 */
    @GetMapping("/ticket-count")
    public Result<Long> ticketCount() {
        return Result.ok(ticketService.count());
    }

    /** 在售票数（status = 1） */
    @GetMapping("/on-sale")
    public Result<Long> onSale() {
        return Result.ok(ticketService.pageQuery(1, 100, null, 1).getTotal());
    }
}