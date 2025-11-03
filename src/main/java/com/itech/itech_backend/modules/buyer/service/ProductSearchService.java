package com.itech.itech_backend.modules.buyer.service;

import com.itech.itech_backend.modules.shared.dto.ProductSearchDto;
import com.itech.itech_backend.modules.buyer.model.Product;
import com.itech.itech_backend.modules.buyer.repository.BuyerCategoryRepository;
import com.itech.itech_backend.modules.buyer.repository.BuyerProductRepository;
import com.itech.itech_backend.modules.vendor.model.Vendors;
import com.itech.itech_backend.modules.vendor.repository.VendorsRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProductSearchService {

    private final BuyerProductRepository productRepository;
    private final BuyerCategoryRepository categoryRepository;
    private final VendorsRepository vendorsRepository;

    public Page<Product> searchProducts(ProductSearchDto searchDto, Pageable pageable) {
        return productRepository.searchProducts(
                searchDto.getQuery(),
                searchDto.getCategoryId(),
                searchDto.getSubCategoryId(),
                searchDto.getMicroCategoryId(),   // maps to @Param("microcategoryId") in repo
                searchDto.getCity(),
                searchDto.getState(),
                searchDto.getMinPrice(),
                searchDto.getMaxPrice(),
                searchDto.getVendorId(),
                searchDto.getIsActive(),
                pageable
        );
    }

    public List<Product> getFeaturedProducts(int limit) {
        return productRepository
                .findTopFeaturedProducts(PageRequest.of(0, Math.max(1, limit)))
                .getContent();
    }

    public List<Product> getRecentProducts(int limit) {
        return productRepository
                .findTopRecentProducts(PageRequest.of(0, Math.max(1, limit)))
                .getContent();
    }

    public Page<Product> getProductsByCategory(Long categoryId, Pageable pageable) {
        return productRepository.findByCategoryId(categoryId, pageable);
    }

    public Page<Product> getProductsByVendor(Long vendorId, Pageable pageable) {
        return productRepository.findByVendorId(vendorId, pageable);
    }

    public List<String> getSearchSuggestions(String query, int limit) {
        if (query == null || query.trim().isEmpty()) return Collections.emptyList();
        return productRepository.findDistinctByNameContainingIgnoreCase(
                query.toLowerCase(),
                PageRequest.of(0, Math.max(1, limit))
        );
    }

    /**
     * Build search filters (price range, brands, cities, states, categories).
     */
    public Map<String, Object> getSearchFilters(Long categoryId) {
        Map<String, Object> filters = new HashMap<String, Object>();
        try {
            // Price range (robust casts)
            Object[] priceRange = productRepository.findPriceRange();
            if (priceRange != null && priceRange.length >= 2) {
                Double min = toDouble(priceRange[0]);
                Double max = toDouble(priceRange[1]);
                if (min != null && max != null) {
                    Map<String, Double> priceFilter = new HashMap<String, Double>();
                    priceFilter.put("min", min);
                    priceFilter.put("max", max);
                    filters.put("priceRange", priceFilter);
                }
            }

            // Brands
            List<String> brands = productRepository.findDistinctBrands();
            if (brands == null) brands = Collections.emptyList();
            filters.put("brands", brands);

            // Cities / States from Vendors entity
            List<Vendors> vendors = vendorsRepository.findAll();
            List<String> cities = vendors.stream()
                    .map(Vendors::getCity)
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.<String>toList());
            filters.put("cities", cities);

            List<String> states = vendors.stream()
                    .map(Vendors::getState)
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.<String>toList());
            filters.put("states", states);

            // Vendor types (static)
            filters.put("vendorTypes", Arrays.asList("BASIC", "PREMIUM", "ENTERPRISE"));

            // Categories (don’t assume custom findAllActive)
            filters.put("categories", categoryId == null
                    ? categoryRepository.findAll()
                    : Collections.emptyList());

            log.info("Generated search filters: brands={}, cities={}", brands.size(), cities.size());
        } catch (Exception e) {
            log.error("Error generating search filters", e);
        }
        return filters;
    }

    public Map<String, Object> getAvailableFilters(ProductSearchDto searchDto) {
        Map<String, Object> filters = new HashMap<String, Object>();
        try {
            List<String> brands = productRepository.findDistinctBrands();
            if (brands == null) brands = Collections.emptyList();
            filters.put("brands", brands);

            List<Vendors> vendors = vendorsRepository.findAll();
            List<String> cities = vendors.stream()
                    .map(Vendors::getCity)
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.<String>toList());
            filters.put("cities", cities);

            List<String> states = vendors.stream()
                    .map(Vendors::getState)
                    .filter(Objects::nonNull)
                    .map(String::trim)
                    .filter(s -> !s.isEmpty())
                    .distinct()
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .collect(Collectors.<String>toList());
            filters.put("states", states);

        } catch (Exception e) {
            log.error("Error getting available filters", e);
        }
        return filters;
    }

    public List<Product> getTrendingProducts(int limit) {
        try {
            Pageable pageable = PageRequest.of(
                    0, Math.max(1, limit),
                    Sort.by(Sort.Direction.DESC, "viewCount", "createdAt")
            );
            return productRepository.findByIsActiveTrueAndIsApprovedTrue(pageable).getContent();
        } catch (Exception e) {
            log.error("Error getting trending products", e);
            return Collections.emptyList();
        }
    }

    public List<Product> getSimilarProducts(Long productId, int limit) {
        try {
            Optional<Product> productOpt = productRepository.findById(productId);
            if (!productOpt.isPresent()) {
                return Collections.emptyList();
            }

            Product product = productOpt.get();
            List<Product> similar = new ArrayList<Product>();

            // same category different id
            similar.addAll(
                    productRepository
                            .findByCategoryIdAndIdNotAndIsActiveTrueAndIsApprovedTrue(
                                    product.getCategory().getId(),
                                    productId,
                                    PageRequest.of(0, Math.max(1, limit))
                            ).getContent()
            );

            if (similar.size() < limit) {
                int remaining = limit - similar.size();
                similar.addAll(
                        productRepository
                                .findByVendorIdAndIdNotAndIsActiveTrueAndIsApprovedTrue(
                                        product.getVendor().getId(),
                                        productId,
                                        PageRequest.of(0, Math.max(1, remaining))
                                ).getContent()
                );
            }

            // distinct by id (Java 8 safe)
            Map<Long, Product> unique = new LinkedHashMap<Long, Product>();
            for (Product p : similar) {
                if (p != null && p.getId() != null && !unique.containsKey(p.getId())) {
                    unique.put(p.getId(), p);
                }
            }
            return new ArrayList<Product>(unique.values()).subList(0, Math.min(limit, unique.size()));

        } catch (Exception e) {
            log.error("Error getting similar products", e);
            return Collections.emptyList();
        }
    }

    @Transactional
    public void trackProductView(Long productId) {
        try {
            productRepository.findById(productId).ifPresent(p -> {
                int vc = p.getViewCount();   // primitive int cannot be null
                p.setViewCount(vc + 1);
                productRepository.save(p);
                log.debug("Tracked view for product ID: {}, new count: {}", productId, p.getViewCount());
            });
        } catch (Exception e) {
            log.error("Error tracking product view", e);
        }
    }


    // ---- helpers ----
    private static Double toDouble(Object o) {
        if (o == null) return null;
        if (o instanceof Double) return (Double) o;
        if (o instanceof Float) return ((Float) o).doubleValue();
        if (o instanceof Integer) return ((Integer) o).doubleValue();
        if (o instanceof Long) return ((Long) o).doubleValue();
        if (o instanceof BigDecimal) return ((BigDecimal) o).doubleValue();
        try {
            return Double.valueOf(o.toString());
        } catch (Exception ignored) {
            return null;
        }
    }
}
