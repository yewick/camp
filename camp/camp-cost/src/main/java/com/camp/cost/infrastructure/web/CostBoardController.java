package com.camp.cost.infrastructure.web;

import com.camp.cost.application.dto.CostBoardCell;
import com.camp.cost.application.service.CostBoardAppService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/cost/board")
public class CostBoardController {

    private final CostBoardAppService costBoardAppService;

    public CostBoardController(CostBoardAppService costBoardAppService) {
        this.costBoardAppService = costBoardAppService;
    }

    @GetMapping
    public List<CostBoardCell> board(@RequestParam(required = false) String month) {
        return costBoardAppService.board(month);
    }
}
