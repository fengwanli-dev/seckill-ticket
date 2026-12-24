package com.fengwanli.seckillticket.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fengwanli.seckillticket.common.BizException;
import com.fengwanli.seckillticket.dto.TicketCreateDTO;
import com.fengwanli.seckillticket.entity.Ticket;
import com.fengwanli.seckillticket.mapper.TicketMapper;
import com.fengwanli.seckillticket.service.RedisStockService;
import com.fengwanli.seckillticket.service.TicketService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;

@Service
public class TicketServiceImpl extends ServiceImpl<TicketMapper, Ticket> implements TicketService {

    private final RedisStockService redisStockService;

    public TicketServiceImpl(RedisStockService redisStockService) {
        this.redisStockService = redisStockService;
    }

    @Override
    public Page<Ticket> pageQuery(int page, int size, String keyword, Integer status) {
        LambdaQueryWrapper<Ticket> wrapper = new LambdaQueryWrapper<>();
        // 只在前端真的传了才拼条件：这就是 MP 的「条件构造」,不用手拼 SQL 的 where 1=1
        wrapper.like(StringUtils.hasText(keyword), Ticket::getTitle, keyword)
               .eq(status != null, Ticket::getStatus, status)
               .orderByDesc(Ticket::getId);
        return page(new Page<>(page, size), wrapper);
    }

    @Override
    public Ticket detail(Long id) {
        Ticket t = getById(id);
        if (t == null) {
            throw new BizException(2001, "票不存在: " + id);
        }
        return t;
    }

    @Override
    public Long create(TicketCreateDTO dto) {
        Ticket t = new Ticket();
        t.setTitle(dto.getTitle());
        t.setPrice(dto.getPrice());
        t.setStock(dto.getStock());
        t.setStatus(1);
        t.setStartTime(dto.getStartTime() == null ? LocalDateTime.now() : dto.getStartTime());
        save(t);
        // 新建的票也要有 Redis 库存 key，否则第一次下单会走「未预热」的兜底分支
        redisStockService.sync(t.getId());
        return t.getId();
    }

    @Override
    public void updateStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException(2002, "status 只能是 0（下架）或 1（在售）");
        }
        Ticket t = detail(id);
        t.setStatus(status);
        updateById(t);
    }
}