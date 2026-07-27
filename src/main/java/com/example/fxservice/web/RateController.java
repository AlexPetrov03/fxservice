package com.example.fxservice.web;

import com.example.fxservice.service.RateService;
import com.example.fxservice.service.RateService.Quote;
import com.example.fxservice.validation.CurrencyCode;
import com.example.fxservice.web.dto.RateResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@Tag(name = "Rates", description = "Live foreign-exchange rates")
public class RateController {

    private final RateService rateService;

    public RateController(RateService rateService) {
        this.rateService = rateService;
    }

    @GetMapping("/rates")
    @Operation(summary = "Get the current exchange rate between two currencies")
    public RateResponse getRate(@RequestParam @CurrencyCode String from,
                                @RequestParam @CurrencyCode String to) {
        String source = from.toUpperCase();
        String target = to.toUpperCase();
        Quote quote = rateService.getRate(source, target);
        return new RateResponse(source, target, quote.rate(), quote.fetchedAt());
    }
}