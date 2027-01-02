package com.camp.cost.infrastructure.web;

import com.camp.cost.application.dto.BudgetCheckResult;
import com.camp.cost.application.service.BudgetAppService;
import com.camp.cost.application.service.BudgetCheckAppService;
import com.camp.cost.domain.model.Budget;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;
import java.util.Map;

/** 预算管理接口：项目月度预算 CRUD + 超支手动复核。 */
@RestController
@RequestMapping("/api/cost/budgets")
public class BudgetController {

    private final BudgetAppService budgetAppService;
    private final BudgetCheckAppService budgetCheckAppService;

    public BudgetController(BudgetAppService budgetAppService, BudgetCheckAppService budgetCheckAppService) {
        this.budgetAppService = budgetAppService;
        this.budgetCheckAppService = budgetCheckAppService;
    }

    @GetMapping
    public List<Budget> list(@RequestParam(required = false) String month) {
        return budgetAppService.list(month == null ? null : BudgetCheckAppService.parseMonth(month, "month"));
    }

    @GetMapping("/{id}")
    public Budget detail(@PathVariable Long id) {
        return budgetAppService.getById(id);
    }

    /** 新建预算：{"project":"order-platform","month":"2026-12","amount":"3000.00"}。 */
    @PostMapping
    public Budget create(@RequestBody Map<String, Object> body) {
        return budgetAppService.create(text(body, "project"), text(body, "month"), text(body, "amount"));
    }

    /** 修改预算：{"month":"2026-12","amount":"3500.00"}，字段缺省保持不变。 */
    @PutMapping("/{id}")
    public Budget update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        return budgetAppService.update(id, text(body, "month"), text(body, "amount"));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> delete(@PathVariable Long id) {
        budgetAppService.delete(id);
        return Map.of("deleted", id);
    }

    /** 手动复核某月超支（缺省当月）：超支项目发预警事件（通知侧按 project:month 去重）。 */
    @PostMapping("/check")
    public List<BudgetCheckResult> check(@RequestParam(required = false) String month) {
        String ym = month == null ? YearMonth.now().toString() : month;
        return budgetCheckAppService.checkMonth(ym);
    }

    private String text(Map<String, Object> body, String key) {
        Object v = body.get(key);
        return v == null ? null : v.toString();
    }
}
