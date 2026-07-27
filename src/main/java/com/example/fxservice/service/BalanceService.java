package com.example.fxservice.service;

import com.example.fxservice.config.FxProperties;
import com.example.fxservice.error.ClientNotFoundException;
import com.example.fxservice.repository.BalanceRepository;
import com.example.fxservice.repository.ClientRepository;
import com.example.fxservice.util.MoneyMath;
import com.example.fxservice.web.dto.BalanceView;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BalanceService {

    private final ClientRepository clientRepository;
    private final BalanceRepository balanceRepository;
    private final int amountScale;

    public BalanceService(ClientRepository clientRepository, BalanceRepository balanceRepository,
                          FxProperties properties) {
        this.clientRepository = clientRepository;
        this.balanceRepository = balanceRepository;
        this.amountScale = properties.money().amountScale();
    }

    @Transactional(readOnly = true)
    public List<BalanceView> getBalances(String clientId) {
        if (!clientRepository.existsById(clientId)) {
            throw new ClientNotFoundException(clientId);
        }
        return balanceRepository.findByClientIdOrderByCurrencyAsc(clientId).stream()
                .map(b -> new BalanceView(b.getCurrency(),
                        b.getAmount().setScale(amountScale, MoneyMath.ROUNDING)))
                .toList();
    }
}