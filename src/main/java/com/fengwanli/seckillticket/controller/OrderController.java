package com.fengwanli.seckillticket.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fengwanli.seckillticket.common.Result;
import com.fengwanli.seckillticket.dto.OrderCreateDTO;
import com.fengwanli.seckillticket.entity.Order;
import com.fengwanli.seckillticket.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /** 5. 下单 */
    @PostMapping
    public Result<Long> create(@RequestBody @Valid OrderCreateDTO dto) {
        return Result.ok(orderService.create(dto));
    }

    /** 6. 订单详情 */
    @GetMapping("/{id}")
    public Result<Order> detail(@PathVariable Long id) {
        return Result.ok(orderService.detail(id));
    }

    /** 7. 某用户的订单列表 */
    @GetMapping
    public Result<Page<Order>> pageByUser(@RequestParam Long userId,
                                          @RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "10") int size) {
        return Result.ok(orderService.pageByUser(userId, page, size));
    }

    /** 8. 取消订单（回补库存） */
    @PutMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id) {
        orderService.cancel(id);
        return Result.ok();
    }
}