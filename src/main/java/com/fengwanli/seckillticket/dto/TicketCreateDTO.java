package com.fengwanli.seckillticket.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 新增票的请求体 */
@Data
public class TicketCreateDTO {

    @NotBlank(message = "票名不能为空")
    @Size(max = 64, message = "票名最多 64 字")
    private String title;

    @NotNull(message = "价格不能为空")
    @DecimalMin(value = "0.01", message = "价格必须大于 0")
    private BigDecimal price;

    @NotNull(message = "库存不能为空")
    @Min(value = 0, message = "库存不能为负")
    private Integer stock;

    /** 为空时默认当前时间 */
    private LocalDateTime startTime;
}