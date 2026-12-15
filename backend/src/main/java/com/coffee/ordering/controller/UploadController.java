package com.coffee.ordering.controller;
import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.service.ImageStorage;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.util.Map;
@RestController
public class UploadController {
    private final ImageStorage images;
    public UploadController(ImageStorage images) { this.images=images; }
    @PostMapping("/api/admin/uploads") public ApiResponse<Map<String,String>> upload(@RequestParam("file") MultipartFile file) {
        return ApiResponse.success(Map.of("url",images.store(file)));
    }
}
