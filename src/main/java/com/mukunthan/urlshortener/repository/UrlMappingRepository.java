package com.mukunthan.urlshortener.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mukunthan.urlshortener.model.UrlMapping;
import java.util.List;

public interface UrlMappingRepository extends JpaRepository<UrlMapping, Long> {

    Optional<UrlMapping> findByShortCode(String shortCode);

    boolean existsByShortCode(String shortCode);
    List<UrlMapping> findByUserIdOrderByCreatedAtDesc(Long userId);
}