package com.example.fxservice.service;

import com.example.fxservice.domain.Conversion;
import com.example.fxservice.repository.ConversionRepository;
import com.example.fxservice.repository.ConversionSpecifications;
import com.example.fxservice.web.dto.ConversionSummary;
import com.example.fxservice.web.dto.PageResponse;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversionQueryService {

    private final ConversionRepository conversionRepository;

    public ConversionQueryService(ConversionRepository conversionRepository) {
        this.conversionRepository = conversionRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<ConversionSummary> search(String transactionId, LocalDate date,
                                                  String clientId, Pageable pageable) {

        Specification<Conversion> spec =
                ConversionSpecifications.byFilters(transactionId, date, clientId);
        Page<Conversion> page = conversionRepository.findAll(spec, pageable);
        List<ConversionSummary> content = page.getContent().stream()
                .map(ConversionSummary::from)
                .toList();
        return PageResponse.of(page, content);
    }
}