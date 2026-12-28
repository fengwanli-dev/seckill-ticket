package com.fengwanli.seckillticket.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 订单
 */
@Data
@TableName("orders")
public class Order {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long ticketId;

    private Integer quantity;

    private BigDecimal amount;

    /** 0 待支付 / 1 已支付 / 2 已取消 / 3 超时关闭 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime paidAt;
}