package com.fengwanli.seckillticket.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fengwanli.seckillticket.entity.Order;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface OrderMapper extends BaseMapper<Order> {

    /**
     * 扣库存：把「还有货」这个判断压进 WHERE，交给数据库原子执行。
     * 返回受影响行数：1 成功，0 说明库存已经没了。
     * 这就是防超卖的核心 —— 不是先查再改，而是一条语句完成。
     */
    @Update("UPDATE ticket SET stock = stock - #{qty} WHERE id = #{ticketId} AND stock >= #{qty}")
    int deductStock(@Param("ticketId") Long ticketId, @Param("qty") int qty);

    /** 回补库存（取消订单时用） */
    @Update("UPDATE ticket SET stock = stock + #{qty} WHERE id = #{ticketId}")
    int restoreStock(@Param("ticketId") Long ticketId, @Param("qty") int qty);
}