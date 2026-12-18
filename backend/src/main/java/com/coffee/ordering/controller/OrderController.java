package com.coffee.ordering.controller;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.dto.CommerceDto.*;
import com.coffee.ordering.service.CommerceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class OrderController {
    private final CommerceService commerce;
    public OrderController(CommerceService commerce) { this.commerce=commerce; }
    @PostMapping("/orders/preview") public ApiResponse<QuoteView> preview(Authentication auth,@Valid @RequestBody PreviewRequest body) { return ApiResponse.success(commerce.preview(userId(auth),body)); }
    @PostMapping("/orders") public ApiResponse<OrderView> create(Authentication auth,@Valid @RequestBody SubmitRequest body) { return ApiResponse.success(commerce.createOrder(userId(auth),body)); }
    @GetMapping("/orders") public ApiResponse<PageView<OrderView>> userOrders(Authentication auth,
            @RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,
            @RequestParam(defaultValue="10") @Min(1) @Max(100) int size,
            @RequestParam(required=false) @Pattern(regexp="PENDING|PREPARING|DELIVERING|DELIVERED|COMPLETED|CANCELLED") String status) {
        return ApiResponse.success(commerce.userOrders(userId(auth),page,size,status));
    }
    @GetMapping("/orders/{id}") public ApiResponse<OrderView> userOrder(Authentication auth,@PathVariable @Positive long id) { return ApiResponse.success(commerce.userOrder(userId(auth),id)); }
    @PostMapping("/orders/{id}/cancel") public ApiResponse<OrderView> cancel(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody(required=false) CancelInput body) {
        return ApiResponse.success(commerce.cancel(userId(auth),id,body==null?"":body.reason()));
    }
    @PostMapping("/orders/{id}/confirm") public ApiResponse<OrderView> confirm(Authentication auth,@PathVariable @Positive long id) { return ApiResponse.success(commerce.confirm(userId(auth),id)); }

    @GetMapping("/admin/orders") public ApiResponse<PageView<OrderView>> adminOrders(
            @RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,
            @RequestParam(defaultValue="10") @Min(1) @Max(100) int size,
            @RequestParam(required=false) @Pattern(regexp="PENDING|PREPARING|DELIVERING|DELIVERED|COMPLETED|CANCELLED") String status,
            @RequestParam(required=false) @Size(max=64) String keyword) {
        return ApiResponse.success(commerce.adminOrders(page,size,status,keyword));
    }
    @GetMapping("/admin/orders/{id}") public ApiResponse<OrderView> adminOrder(@PathVariable @Positive long id) { return ApiResponse.success(commerce.adminOrder(id)); }
    @PutMapping("/admin/orders/{id}/status") public ApiResponse<OrderView> updateStatus(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody StatusInput body) {
        return ApiResponse.success(commerce.setAdminStatus(userId(auth),id,body.status(),body.note()));
    }
    @PostMapping("/admin/orders/{id}/cancel") public ApiResponse<OrderView> adminCancel(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody(required=false) CancelInput body) {
        return ApiResponse.success(commerce.adminCancel(userId(auth),id,body==null?"":body.reason()));
    }
    private static long userId(Authentication auth) { return Long.parseLong(auth.getName()); }
}
