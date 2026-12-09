package com.fengwanli.seckillticket.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fengwanli.seckillticket.dto.TicketCreateDTO;
import com.fengwanli.seckillticket.entity.Ticket;

public interface TicketService extends IService<Ticket> {

    /** 分页 + 条件查询。status 传 null 表示全部 */
    Page<Ticket> pageQuery(int page, int size, String keyword, Integer status);

    Ticket detail(Long id);

    Long create(TicketCreateDTO dto);

    void updateStatus(Long id, Integer status);
}