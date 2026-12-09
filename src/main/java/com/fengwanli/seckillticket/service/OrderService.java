package com.fengwanli.seckillticket.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.fengwanli.seckillticket.dto.OrderCreateDTO;
import com.fengwanli.seckillticket.entity.Order;

public interface OrderService extends IService<Order> {

    /** 下单：扣库存 + 落单，同一个事务 */
    Long create(OrderCreateDTO dto);

    Order detail(Long id);

    Page<Order> pageByUser(Long userId, int page, int size);

    /** 取消订单：只允许待支付的单，取消后回补库存 */
    void cancel(Long id);
}