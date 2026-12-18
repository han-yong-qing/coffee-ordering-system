package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.dto.FeedbackDto.ChatAnswer;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import io.netty.channel.ChannelOption;
import java.net.URI;
import java.util.concurrent.TimeoutException;

@Service
public class AiChatService {
    private static final Logger log=LoggerFactory.getLogger(AiChatService.class);
    private static final Pattern PHONE=Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private record Window(long start,int count) { }
    private final boolean enabled; private final String baseUrl,key,model; private final int timeoutSeconds,connectTimeoutSeconds,maxTokens;
    private final Map<Long,Window> windows=new HashMap<>();
    public AiChatService(@Value("${app.ai.enabled:false}") boolean enabled,@Value("${app.ai.base-url:}") String baseUrl,
            @Value("${app.ai.api-key:}") String key,@Value("${app.ai.model:}") String model,
            @Value("${app.ai.timeout-seconds:20}") int timeoutSeconds,
            @Value("${app.ai.connect-timeout-seconds:5}") int connectTimeoutSeconds,
            @Value("${app.ai.max-output-tokens:500}") int maxTokens) {
        this.enabled=enabled;this.baseUrl=baseUrl;this.key=key;this.model=model;this.timeoutSeconds=Math.max(1,Math.min(timeoutSeconds,30));
        this.connectTimeoutSeconds=Math.max(1,Math.min(connectTimeoutSeconds,5));this.maxTokens=Math.max(1,Math.min(maxTokens,1000));
    }
    public ChatAnswer chat(long userId,String raw) {
        String question=raw==null?"":raw.trim();
        if(question.isEmpty()||question.length()>500) throw new BusinessException(HttpStatus.BAD_REQUEST,40000,"问题长度需为 1～500 个字符");
        if(PHONE.matcher(question).find()) throw new BusinessException(HttpStatus.BAD_REQUEST,40000,"请勿在问题中填写手机号等个人信息");
        if(!enabled||baseUrl.isBlank()||key.isBlank()||model.isBlank()) throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,50304,"咖啡助手尚未配置，请稍后再试");
        limit(userId);
        String requestId=UUID.randomUUID().toString(); long start=System.nanoTime();
        try {
            URI endpoint=URI.create(baseUrl.replaceAll("/+$", "")+"/chat/completions");
            if(!Set.of("http","https").contains(endpoint.getScheme())||endpoint.getHost()==null) throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,50304,"咖啡助手配置无效，请联系门店");
            HttpClient http=HttpClient.create().option(ChannelOption.CONNECT_TIMEOUT_MILLIS,connectTimeoutSeconds*1000).responseTimeout(Duration.ofSeconds(timeoutSeconds));
            JsonNode body=WebClient.builder().clientConnector(new ReactorClientHttpConnector(http)).baseUrl(baseUrl.replaceAll("/+$", ""))
                    .codecs(c->c.defaultCodecs().maxInMemorySize(65536))
                    .defaultHeader("Authorization","Bearer "+key).build().post().uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON).bodyValue(payload(question))
                    .retrieve().onStatus(s->s.isError(),res->res.releaseBody().then(reactor.core.publisher.Mono.error(providerError(res.statusCode().value()))))
                    .bodyToMono(JsonNode.class).timeout(Duration.ofSeconds(timeoutSeconds)).block(Duration.ofSeconds(timeoutSeconds+1));
            String answer=body==null?"":body.path("choices").path(0).path("message").path("content").asText("").trim();
            if(answer.isBlank()||answer.length()>5000) throw new IllegalStateException("empty or oversized model response");
            log.info("AI request {} completed in {} ms",requestId,(System.nanoTime()-start)/1_000_000);return new ChatAnswer(answer,requestId);
        } catch(Exception ex) {
            log.warn("AI request {} failed ({}) after {} ms",requestId,ex.getClass().getSimpleName(),(System.nanoTime()-start)/1_000_000);
            if(ex instanceof BusinessException business) throw business;
            Throwable cause=ex;while(cause.getCause()!=null&&cause.getCause()!=cause)cause=cause.getCause();
            if(cause instanceof TimeoutException||cause.getClass().getSimpleName().contains("Timeout")) throw new BusinessException(HttpStatus.GATEWAY_TIMEOUT,50404,"咖啡助手响应超时，请稍后重试");
            throw new BusinessException(HttpStatus.BAD_GATEWAY,50204,"咖啡助手暂时繁忙，请稍后重试");
        }
    }
    private Map<String,Object> payload(String question) {
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("model",model);result.put("temperature",0.5);result.put("max_tokens",maxTokens);result.put("stream",false);
        result.put("messages",List.of(Map.of("role","system","content","你是青禾咖啡的咖啡知识助手。只回答咖啡知识与一般口味建议。基础知识：拿铁由浓缩咖啡、蒸汽牛奶和少量奶泡组成；澳白（Flat White）同样使用浓缩咖啡与牛奶，通常奶泡更薄、咖啡风味更浓，不默认加香草糖浆。未知内容请明确说明不确定，不编造。涉及本店价格、库存和配送，请引导查看实际点餐页面。回答简洁、友好，控制在200字以内。不要声称能够处理订单。"),Map.of("role","user","content",question)));
        if(model.toLowerCase(Locale.ROOT).startsWith("glm-4.7")) result.put("thinking",Map.of("type","disabled"));
        return result;
    }
    private synchronized void limit(long userId) {
        long now=Instant.now().getEpochSecond();
        windows.entrySet().removeIf(e->now-e.getValue().start()>=60);
        if(!windows.containsKey(userId)&&windows.size()>=10000) throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,42904,"咖啡助手繁忙，请稍后再试");
        windows.compute(userId,(id,w)->{ if(w==null) return new Window(now,1); if(w.count()>=5) throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS,42904,"提问太频繁，请稍后再试"); return new Window(w.start(),w.count()+1); });
    }
    private static BusinessException providerError(int status) {
        if(status==402) return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,50305,"咖啡助手服务额度不足，请联系门店");
        if(status==429) return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,50305,"免费模型当前繁忙，请稍后再试");
        if(status==401||status==403) return new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,50304,"咖啡助手配置暂不可用，请联系门店");
        return new BusinessException(HttpStatus.BAD_GATEWAY,50204,"咖啡助手暂时不可用，请稍后重试");
    }
}
