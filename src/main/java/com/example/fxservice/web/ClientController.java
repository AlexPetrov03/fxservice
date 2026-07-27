package com.example.fxservice.web;

import com.example.fxservice.service.BalanceService;
import com.example.fxservice.web.dto.BalanceView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@Tag(name = "Clients", description = "Client balances")
public class ClientController {

    private final BalanceService balanceService;

    public ClientController(BalanceService balanceService) {
        this.balanceService = balanceService;
    }

    @GetMapping("/clients/{clientId}/balances")
    @Operation(summary = "Get a client's current balances, one row per currency held")
    public List<BalanceView> balances(@PathVariable @NotBlank String clientId) {
        return balanceService.getBalances(clientId);
    }
}