package com.example.fxservice.web;

import com.example.fxservice.error.InvalidRequestException;
import com.example.fxservice.service.ConversionQueryService;
import com.example.fxservice.service.ConversionService;
import com.example.fxservice.web.dto.ConversionRequest;
import com.example.fxservice.web.dto.ConversionResponse;
import com.example.fxservice.web.dto.ConversionSummary;
import com.example.fxservice.web.dto.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@Tag(name = "Conversions", description = "Currency conversions and history")
public class ConversionController {

    private final ConversionService conversionService;
    private final ConversionQueryService conversionQueryService;

    public ConversionController(ConversionService conversionService,
                                ConversionQueryService conversionQueryService) {
        this.conversionService = conversionService;
        this.conversionQueryService = conversionQueryService;
    }

    @PostMapping("/conversions")
    @Operation(summary = "Convert an amount for a client, debiting/crediting balances atomically")
    public ConversionResponse convert(
            @Parameter(description = "Client identifier", required = true)
            @RequestHeader("X-Client-Id") @NotBlank String clientId,
            @Parameter(description = "Optional idempotency key; a replay of a successful "
                    + "conversion returns the original result and never debits twice. Requests "
                    + "that fail validation or business checks are not memoized and may be retried.")
            @RequestHeader(value = "Idempotency-Key", required = false) @Size(max = 128) String idempotencyKey,
            @Valid @RequestBody ConversionRequest request) {

        String source = request.sourceCurrency().toUpperCase();
        String target = request.targetCurrency().toUpperCase();
        if (source.equals(target)) {
            throw new InvalidRequestException("sourceCurrency and targetCurrency must differ");
        }
        String key = (idempotencyKey == null || idempotencyKey.isBlank()) ? null : idempotencyKey.trim();

        return conversionService.convert(clientId.trim(), source, target, request.amount(), key);
    }

    @GetMapping("/conversions")
    @Operation(summary = "Paginated conversion history filtered by transactionId, date, or clientId")
    public PageResponse<ConversionSummary> history(
            @RequestParam(required = false) String transactionId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) String clientId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {

        String transactionFilter = trimToNull(transactionId);
        String clientFilter = trimToNull(clientId);
        if (transactionFilter == null && date == null && clientFilter == null) {
            throw new InvalidRequestException(
                    "At least one filter (transactionId, date, or clientId) must be provided");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return conversionQueryService.search(transactionFilter, date, clientFilter, pageable);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}