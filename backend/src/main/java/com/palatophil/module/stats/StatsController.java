package com.palatophil.module.stats;

import com.palatophil.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Tag(name = "统计")
@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final JdbcTemplate jdbcTemplate;

    @Operation(summary = "后台仪表盘总览")
    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        Map<String, Object> data = new HashMap<>();
        data.put("userCount", count("sys_user"));
        data.put("recipeCount", count("recipe"));
        data.put("sessionCount", count("coop_session"));
        data.put("orderCount", count("prep_order"));
        return Result.ok(data);
    }

    private Long count(String table) {
        Long n = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM `" + table + "` WHERE deleted = 0", Long.class);
        return n == null ? 0L : n;
    }
}
