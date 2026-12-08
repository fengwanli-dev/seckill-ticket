package com.fengwanli.seckillticket.controller;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
public class HelloController {

    private final JdbcTemplate jdbcTemplate;

    public HelloController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/hello")
    public String hello() {
        return "ok";
    }

    @GetMapping("/db/ping")
    public Map<String, Object> dbPing() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("selectOne", jdbcTemplate.queryForObject("SELECT 1", Integer.class));
        result.put("database", jdbcTemplate.queryForObject("SELECT DATABASE()", String.class));
        result.put("ticketRows", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM ticket", Integer.class));
        result.put("orderRows", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM `orders`", Integer.class));
        return result;
    }

}