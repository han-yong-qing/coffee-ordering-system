package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import java.util.Map;

@Component
public class WechatClient {
    private final String appId;
    private final String appSecret;
    private final RestClient client;
    public WechatClient(@Value("${app.wechat.app-id:}") String appId,
                        @Value("${app.wechat.app-secret:}") String appSecret) {
        this.appId = appId; this.appSecret = appSecret;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000); factory.setReadTimeout(8000);
        client = RestClient.builder().requestFactory(factory).baseUrl("https://api.weixin.qq.com").build();
    }
    public boolean configured() { return !appId.isBlank() && !appSecret.isBlank(); }
    public String exchange(String code) {
        if (!configured()) throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, 50302, "微信登录尚未配置");
        try {
            Map<?, ?> result = client.get().uri(uri -> uri.path("/sns/jscode2session")
                    .queryParam("appid", appId).queryParam("secret", appSecret).queryParam("js_code", code)
                    .queryParam("grant_type", "authorization_code").build()).retrieve().body(Map.class);
            if (result == null || result.get("openid") == null || result.get("openid").toString().isBlank()) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, 40002, "微信登录凭证无效，请重试");
            }
            return result.get("openid").toString();
        } catch (BusinessException ex) { throw ex; }
        catch (Exception ex) { throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, 50302, "微信登录暂不可用"); }
    }
}
