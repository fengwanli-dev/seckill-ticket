package com.fengwanli.seckillticket.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/** 下单请求体 */
@Data
public class OrderCreateDTO {

    @NotNull(message = "用户 id 不能为空")
    private Long userId;

    @NotNull(message = "票 id 不能为空")
    private Long ticketId;

    @NotNull(message = "数量不能为空")
    @Min(value = 1, message = "至少买 1 张")
    @Max(value = 5, message = "一次最多买 5 张")
    private Integer quantity;
}