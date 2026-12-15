package com.coffee.ordering.controller;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.dto.CatalogDto.*;
import com.coffee.ordering.repository.CatalogRepository;
import com.coffee.ordering.service.CatalogService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CatalogController {
    private final CatalogRepository repo;
    private final CatalogService service;
    public CatalogController(CatalogRepository repo,CatalogService service) { this.repo=repo;this.service=service; }
    @GetMapping("/categories") public ApiResponse<List<CategoryView>> categories() { return ApiResponse.success(repo.categories(false)); }
    @GetMapping("/admin/categories") public ApiResponse<List<CategoryView>> adminCategories() { return ApiResponse.success(repo.categories(true)); }
    @PostMapping("/admin/categories") public ApiResponse<Map<String,Long>> createCategory(@Valid @RequestBody CategoryInput body) { return ApiResponse.success(Map.of("id",service.createCategory(body))); }
    @PutMapping("/admin/categories/{id}") public ApiResponse<Void> updateCategory(@PathVariable @Positive long id,@Valid @RequestBody CategoryInput body) { service.updateCategory(id,body);return ApiResponse.success(null); }
    @DeleteMapping("/admin/categories/{id}") public ApiResponse<Void> deleteCategory(@PathVariable @Positive long id) { service.deleteCategory(id);return ApiResponse.success(null); }
    @GetMapping("/products") public ApiResponse<PageView<ProductView>> products(
            @RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,@RequestParam(defaultValue="10") @Min(1) @Max(100) int size,
            @RequestParam(required=false) @Size(max=100) String keyword,@RequestParam(required=false) @Positive Long categoryId,
            @RequestParam(required=false) @Pattern(regexp="new|recommended") String feature) {
        return ApiResponse.success(repo.products(false,page,size,keyword,categoryId,null,feature));
    }
    @GetMapping("/admin/products") public ApiResponse<PageView<ProductView>> adminProducts(
            @RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,@RequestParam(defaultValue="10") @Min(1) @Max(100) int size,
            @RequestParam(required=false) @Size(max=100) String keyword,@RequestParam(required=false) @Positive Long categoryId,
            @RequestParam(required=false) @Min(0) @Max(1) Integer status) {
        return ApiResponse.success(repo.products(true,page,size,keyword,categoryId,status,null));
    }
    @GetMapping("/products/{id}") public ApiResponse<ProductView> product(@PathVariable @Positive long id) { return ApiResponse.success(repo.product(id,false)); }
    @GetMapping("/admin/products/{id}") public ApiResponse<ProductView> adminProduct(@PathVariable @Positive long id) { return ApiResponse.success(repo.product(id,true)); }
    @PostMapping("/admin/products") public ApiResponse<Map<String,Long>> createProduct(@Valid @RequestBody ProductInput body) { return ApiResponse.success(Map.of("id",service.createProduct(body))); }
    @PutMapping("/admin/products/{id}") public ApiResponse<Void> updateProduct(@PathVariable @Positive long id,@Valid @RequestBody ProductInput body) { service.updateProduct(id,body);return ApiResponse.success(null); }
    @DeleteMapping("/admin/products/{id}") public ApiResponse<Void> deleteProduct(@PathVariable @Positive long id) { service.deleteProduct(id);return ApiResponse.success(null); }
    @GetMapping("/banners") public ApiResponse<List<BannerView>> banners() { return ApiResponse.success(repo.banners(false)); }
    @GetMapping("/admin/banners") public ApiResponse<List<BannerView>> adminBanners() { return ApiResponse.success(repo.banners(true)); }
    @PostMapping("/admin/banners") public ApiResponse<Map<String,Long>> createBanner(@Valid @RequestBody BannerInput body) { return ApiResponse.success(Map.of("id",service.createBanner(body))); }
    @PutMapping("/admin/banners/{id}") public ApiResponse<Void> updateBanner(@PathVariable @Positive long id,@Valid @RequestBody BannerInput body) { service.updateBanner(id,body);return ApiResponse.success(null); }
    @DeleteMapping("/admin/banners/{id}") public ApiResponse<Void> deleteBanner(@PathVariable @Positive long id) { service.deleteBanner(id);return ApiResponse.success(null); }
}
