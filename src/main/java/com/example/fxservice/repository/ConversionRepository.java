package com.example.fxservice.repository;

import com.example.fxservice.domain.Conversion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ConversionRepository
        extends JpaRepository<Conversion, Long>, JpaSpecificationExecutor<Conversion> {
}