package com.fengwanli.seckillticket.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fengwanli.seckillticket.common.Result;
import com.fengwanli.seckillticket.dto.TicketCreateDTO;
import com.fengwanli.seckillticket.entity.Ticket;
import com.fengwanli.seckillticket.service.TicketService;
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
@RequestMapping("/api/tickets")
@RequiredArgsConstructor
public class TicketController {

    private final TicketService ticketService;

    /** 1. 分页 + 条件查询 */
    @GetMapping
    public Result<Page<Ticket>> page(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size,
                                     @RequestParam(required = false) String keyword,
                                     @RequestParam(required = false) Integer status) {
        return Result.ok(ticketService.pageQuery(page, size, keyword, status));
    }

    /** 2. 详情 */
    @GetMapping("/{id}")
    public Result<Ticket> detail(@PathVariable Long id) {
        return Result.ok(ticketService.detail(id));
    }

    /** 3. 新增票 */
    @PostMapping
    public Result<Long> create(@RequestBody @Valid TicketCreateDTO dto) {
        return Result.ok(ticketService.create(dto));
    }

    /** 4. 上下架 */
    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestParam Integer status) {
        ticketService.updateStatus(id, status);
        return Result.ok();
    }
}