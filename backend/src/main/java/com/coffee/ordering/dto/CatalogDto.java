package com.coffee.ordering.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class CatalogDto {
    private CatalogDto() { }
    public record CategoryInput(@NotBlank @Size(max=64) String name, @Min(0) int sort,
                                @Min(0) @Max(1) int status) { }
    public record SpecInput(Long id,
            @NotBlank @Pattern(regexp="[A-Z][A-Z0-9_]{0,31}") String groupCode,
            @NotBlank @Size(max=32) String groupName,
            @NotBlank @Size(max=64) String optionName,
            @NotNull @DecimalMin("0.00") @Digits(integer=7,fraction=2) BigDecimal priceDelta,
            boolean required, boolean defaultOption, @Min(0) @Max(1) int status, @Min(0) int sort) { }
    public record ProductInput(@NotNull @Positive Long categoryId,
            @NotBlank @Size(max=100) String name,
            @NotNull @DecimalMin("0.01") @Digits(integer=7,fraction=2) BigDecimal price,
            @Min(0) @Max(1000000) int stock,
            @NotBlank @Size(max=500) String imageUrl,
            @NotNull @Size(max=2000) String description,
            @Min(0) @Max(1) int status, boolean isNew, boolean isRecommended, @Min(0) int sort,
            @PositiveOrZero Integer version,
            @NotNull @Size(max=100) List<@NotNull @Valid SpecInput> specs) { }
    public record BannerInput(@NotBlank @Size(max=100) String title,
            @NotBlank @Size(max=500) String imageUrl,
            @NotNull @Pattern(regexp="NONE|PRODUCT") String linkType,
            @Positive Long productId, @Min(0) int sort, @Min(0) @Max(1) int status) { }
    public record CategoryView(Long id, String name, int sort, int status) { }
    public record ProductView(Long id, Long categoryId, String categoryName, String name, BigDecimal price,
            int stock, String imageUrl, String description, int status, boolean isNew, boolean isRecommended,
            int sales, int sort, int version, List<SpecInput> specs) {
        public ProductView withSpecs(List<SpecInput> value) {
            return new ProductView(id,categoryId,categoryName,name,price,stock,imageUrl,description,status,
                    isNew,isRecommended,sales,sort,version,value);
        }
    }
    public record BannerView(Long id,String title,String imageUrl,String linkType,Long productId,int sort,int status) { }
    public record PageView<T>(List<T> records, long total, int page, int size) { }
}
