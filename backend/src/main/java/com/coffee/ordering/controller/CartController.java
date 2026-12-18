package com.coffee.ordering.controller;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.dto.CommerceDto.CartAdd;
import com.coffee.ordering.dto.CommerceDto.CartView;
import com.coffee.ordering.dto.CommerceDto.QuantityInput;
import com.coffee.ordering.service.CommerceService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
public class CartController {
    private final CommerceService commerce;
    public CartController(CommerceService commerce) { this.commerce=commerce; }
    @GetMapping public ApiResponse<CartView> get(Authentication auth) { return ApiResponse.success(commerce.cart(userId(auth))); }
    @PostMapping("/items") public ApiResponse<CartView> add(Authentication auth,@Valid @RequestBody CartAdd body) { return ApiResponse.success(commerce.add(userId(auth),body)); }
    @PutMapping("/items/{id}") public ApiResponse<CartView> quantity(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody QuantityInput body) { return ApiResponse.success(commerce.quantity(userId(auth),id,body.quantity())); }
    @DeleteMapping("/items/{id}") public ApiResponse<CartView> remove(Authentication auth,@PathVariable @Positive long id) { return ApiResponse.success(commerce.remove(userId(auth),id)); }
    @DeleteMapping("/items") public ApiResponse<Void> clear(Authentication auth) { commerce.clear(userId(auth));return ApiResponse.success(null); }
    private static long userId(Authentication auth) { return Long.parseLong(auth.getName()); }
}
