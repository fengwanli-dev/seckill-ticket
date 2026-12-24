package com.fengwanli.seckillticket.config;

import com.fengwanli.seckillticket.service.RedisStockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * 应用起来之后，把数据库里的库存灌一遍到 Redis。
 * 放在 ApplicationRunner 里而不是 @PostConstruct，保证数据源、Mapper 都已经就绪。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockPreloadRunner implements ApplicationRunner {

    private final RedisStockService redisStockService;

    @Override
    public void run(ApplicationArguments args) {
        redisStockService.preloadAll();
    }
}