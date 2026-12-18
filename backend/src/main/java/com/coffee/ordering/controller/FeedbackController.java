package com.coffee.ordering.controller;

import com.coffee.ordering.common.ApiResponse;
import com.coffee.ordering.dto.FeedbackDto.*;
import com.coffee.ordering.service.AiChatService;
import com.coffee.ordering.service.FeedbackService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import com.coffee.ordering.common.BusinessException;
import org.springframework.http.HttpStatus;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class FeedbackController {
    private final FeedbackService feedback; private final AiChatService ai;
    public FeedbackController(FeedbackService feedback,AiChatService ai) { this.feedback=feedback;this.ai=ai; }
    @GetMapping("/products/{id}/comments") public ApiResponse<Page<Map<String,Object>>> productComments(@PathVariable @Positive long id,@RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,@RequestParam(defaultValue="10") @Min(1) @Max(100) int size) { return ApiResponse.success(feedback.productComments(id,page,size)); }
    @PostMapping("/orders/{id}/comment") public ApiResponse<Map<String,Object>> comment(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody CommentInput body) { return ApiResponse.success(feedback.comment(userId(auth),id,body)); }
    @PostMapping("/messages") public ApiResponse<Map<String,Object>> message(Authentication auth,@Valid @RequestBody MessageInput body) { return ApiResponse.success(feedback.message(userId(auth),body)); }
    @GetMapping("/orders/{id}/comment") public ApiResponse<Map<String,Object>> ownComment(Authentication auth,@PathVariable @Positive long id) { return ApiResponse.success(feedback.ownComment(userId(auth),id)); }
    @GetMapping("/messages/mine") public ApiResponse<Page<Map<String,Object>>> myMessages(Authentication auth,@RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,@RequestParam(defaultValue="10") @Min(1) @Max(100) int size) { return ApiResponse.success(feedback.myMessages(userId(auth),page,size)); }
    @PostMapping("/ai/chat") public ApiResponse<ChatAnswer> chat(Authentication auth,@Valid @RequestBody ChatInput body) { return ApiResponse.success(ai.chat(userId(auth),body.question())); }
    @GetMapping("/admin/comments") public ApiResponse<Page<Map<String,Object>>> comments(@RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,@RequestParam(defaultValue="10") @Min(1) @Max(100) int size) { return ApiResponse.success(feedback.comments(page,size)); }
    @PutMapping("/admin/comments/{id}/visibility") public ApiResponse<Void> visibility(@PathVariable @Positive long id,@Valid @RequestBody VisibilityInput input) { feedback.visibility(id,input.visible());return ApiResponse.success(null); }
    @GetMapping("/admin/messages") public ApiResponse<Page<Map<String,Object>>> messages(@RequestParam(defaultValue="1") @Min(1) @Max(1000000) int page,@RequestParam(defaultValue="10") @Min(1) @Max(100) int size) { return ApiResponse.success(feedback.messages(page,size)); }
    @PutMapping("/admin/messages/{id}/reply") public ApiResponse<Map<String,Object>> reply(Authentication auth,@PathVariable @Positive long id,@Valid @RequestBody ReplyInput body) { return ApiResponse.success(feedback.reply(userId(auth),id,body)); }
    @GetMapping("/admin/stats") public ApiResponse<Map<String,Object>> stats(@RequestParam(required=false) String from,@RequestParam(required=false) String to) {
        LocalDate end,start;
        try { end=to==null?LocalDate.now(ZoneId.of("Asia/Shanghai")):LocalDate.parse(to); start=from==null?end.minusDays(6):LocalDate.parse(from); }
        catch(DateTimeParseException ex) { throw new BusinessException(HttpStatus.BAD_REQUEST,40000,"日期格式需为 YYYY-MM-DD"); }
        if(start.isAfter(end)||start.isBefore(end.minusYears(1))) throw new BusinessException(HttpStatus.BAD_REQUEST,40000,"统计时间范围无效，最多查询一年");
        return ApiResponse.success(feedback.stats(start.toString(),end.toString()));
    }
    private static long userId(Authentication auth) { return Long.parseLong(auth.getName()); }
}
