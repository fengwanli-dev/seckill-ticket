package com.fengwanli.seckillticket.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 票（商品）
 * 表字段 start_time 是下划线命名，靠 yml 里的 map-underscore-to-camel-case 自动映射成 startTime
 */
@Data
@TableName("ticket")
public class Ticket {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private BigDecimal price;

    private Integer stock;

    /** 1 在售 / 0 下架 */
    private Integer status;

    private LocalDateTime startTime;
}