package com.coffee.ordering.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;

public final class CommerceDto {
    private CommerceDto() { }
    public record AddressInput(@NotBlank @Size(max=64) String contactName,
            @NotBlank @Pattern(regexp="1[3-9][0-9]{9}") String phone,
            @Size(max=32) String province, @Size(max=32) String city,
            @Size(max=32) String district, @NotBlank @Size(max=255) String detailAddress,
            boolean isDefault) { }
    public record AddressView(Long id, String contactName, String phone, String province,
            String city, String district, String detailAddress, boolean isDefault) { }
    public record CartAdd(@NotNull @Positive Long productId,
            @NotNull @Size(max=10) List<@NotNull @Positive Long> specOptionIds,
            @Min(1) @Max(99) int quantity) { }
    public record QuantityInput(@Min(1) @Max(99) int quantity) { }
    public record CartLine(Long id, Long productId, String productName, String imageUrl,
            String specLabel, BigDecimal unitPrice, int quantity, BigDecimal subtotal,
            int stock, boolean available, String unavailableReason) { }
    public record CartView(List<CartLine> items, BigDecimal goodsAmount, int totalQuantity) { }
    public record PreviewRequest(@NotNull @Positive Long addressId,
            @NotNull @Size(min=1,max=50) List<@NotNull @Positive Long> cartItemIds,
            @Size(max=300) String remark) { }
    public record SubmitRequest(@NotNull @Positive Long addressId,
            @NotNull @Size(min=1,max=50) List<@NotNull @Positive Long> cartItemIds,
            @NotBlank @Size(max=64) String requestId,
            @NotBlank @Pattern(regexp="[a-f0-9]{64}") String quoteId,
            @Size(max=300) String remark) { }
    public record OrderLine(Long productId, String productName, String imageUrl, String specLabel,
            BigDecimal unitPrice, int quantity, BigDecimal lineAmount) { }
    public record QuoteAddress(String contactName, String phone, String fullAddress) { }
    public record QuoteView(String quoteId, QuoteAddress address, List<OrderLine> items,
            BigDecimal goodsAmount, BigDecimal deliveryFee, BigDecimal totalAmount) { }
    public record OrderView(Long id, String orderNo, Long userId, String status, String statusLabel,
            QuoteAddress address, String remark, String cancelReason, BigDecimal goodsAmount,
            BigDecimal deliveryFee, BigDecimal totalAmount, List<OrderLine> items,
            List<StatusEvent> statusHistory, boolean reviewed, long version,
            String createdAt, String deliveredAt, String completedAt) { }
    public record StatusEvent(String fromStatus, String toStatus, String operatorRole,
            String note, String createdAt) { }
    public record StatusInput(@NotBlank @Pattern(regexp="PREPARING|DELIVERING|DELIVERED") String status,
            @Size(max=300) String note) { }
    public record CancelInput(@Size(max=300) String reason) { }
    public record PageView<T>(List<T> records, long total, int page, int size) { }
}
