package com.coffee.ordering.controller;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.dto.CommerceDto.AddressInput;
import com.coffee.ordering.dto.CommerceDto.AddressView;
import com.coffee.ordering.service.AddressService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/addresses")
public class AddressController {
    private final AddressService addresses;
    public AddressController(AddressService addresses) { this.addresses=addresses; }
    @GetMapping public ApiResponse<List<AddressView>> list(Authentication auth) { return ApiResponse.success(addresses.list(userId(auth))); }
    @PostMapping public ApiResponse<AddressView> create(Authentication auth,@Valid @RequestBody AddressInput body) { return ApiResponse.success(addresses.create(userId(auth),body)); }
    @PutMapping("/{id}") public ApiResponse<AddressView> update(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody AddressInput body) { return ApiResponse.success(addresses.update(userId(auth),id,body)); }
    @PutMapping("/{id}/default") public ApiResponse<Map<String,Boolean>> makeDefault(Authentication auth,@PathVariable @Positive long id) { addresses.setDefault(userId(auth),id);return ApiResponse.success(Map.of("success",true)); }
    @DeleteMapping("/{id}") public ApiResponse<Void> delete(Authentication auth,@PathVariable @Positive long id) { addresses.delete(userId(auth),id);return ApiResponse.success(null); }
    private static long userId(Authentication auth) { return Long.parseLong(auth.getName()); }
}
