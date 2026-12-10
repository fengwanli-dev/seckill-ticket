package com.fengwanli.seckillticket.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fengwanli.seckillticket.entity.Order;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface OrderMapper extends BaseMapper<Order> {

    /** 【实验用·错误示范】把库存写成绝对值：先查到多少，再算出来覆盖回去 */
    @Update("UPDATE ticket SET stock = #{stock} WHERE id = #{ticketId}")
    int setStock(@Param("ticketId") Long ticketId, @Param("stock") int stock);

    /** 扣库存：把「还有货」这个判断压进 WHERE，交给数据库原子执行。 */
    @Update("UPDATE ticket SET stock = stock - #{qty} WHERE id = #{ticketId} AND stock >= #{qty}")
    int deductStock(@Param("ticketId") Long ticketId, @Param("qty") int qty);

    /** 回补库存（取消订单时用） */
    @Update("UPDATE ticket SET stock = stock + #{qty} WHERE id = #{ticketId}")
    int restoreStock(@Param("ticketId") Long ticketId, @Param("qty") int qty);
}