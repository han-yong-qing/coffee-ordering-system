package com.coffee.ordering;

import com.coffee.ordering.service.AiChatService;
import com.coffee.ordering.common.BusinessException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.*;

class AiChatServiceTest {
    HttpServer server;String base;AtomicReference<String> payload=new AtomicReference<>();AtomicReference<Integer> status=new AtomicReference<>(200);AtomicReference<String> response=new AtomicReference<>("{\"choices\":[{\"message\":{\"content\":\"拿铁加入较多牛奶。\"}}]}");
    @BeforeEach void setup() throws Exception {
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);base="http://127.0.0.1:"+server.getAddress().getPort()+"/v4";
        server.createContext("/v4/chat/completions",exchange->{payload.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));if(status.get()==599){try{Thread.sleep(1800);}catch(InterruptedException e){Thread.currentThread().interrupt();}}byte[] bytes=response.get().getBytes(StandardCharsets.UTF_8);exchange.getResponseHeaders().add("Content-Type","application/json");exchange.sendResponseHeaders(status.get()==599?200:status.get(),bytes.length);exchange.getResponseBody().write(bytes);exchange.close();});server.start();
    }
    @AfterEach void stop(){server.stop(0);}
    AiChatService service(){return new AiChatService(true,base,"test-key","glm-4.7-flash",1,1,500);}
    @Test void sendsOnlyFixedPromptAndCurrentQuestionAndLimitsUserRate() throws Exception {
        AiChatService ai=service();assertThat(ai.chat(2,"拿铁是什么").answer()).contains("牛奶");
        var body=new ObjectMapper().readTree(payload.get());assertThat(body.path("messages").size()).isEqualTo(2);assertThat(body.path("messages").get(1).path("content").asText()).isEqualTo("拿铁是什么");assertThat(body.path("thinking").path("type").asText()).isEqualTo("disabled");
        for(int i=0;i<4;i++)ai.chat(2,"拿铁是什么");
        assertThatThrownBy(()->ai.chat(2,"拿铁是什么")).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getStatus().value()).isEqualTo(429));
        assertThat(ai.chat(3,"澳白是什么").answer()).isNotBlank();
    }
    @Test void quotaAndAuthenticationFailuresAreMappedWithoutProviderBody(){
        status.set(429);response.set("{\"secret\":\"provider internal details\"}");assertThatThrownBy(()->service().chat(2,"咖啡" )).isInstanceOfSatisfying(BusinessException.class,e->{assertThat(e.getStatus().value()).isEqualTo(503);assertThat(e.getMessage()).doesNotContain("internal");});
        status.set(401);assertThatThrownBy(()->service().chat(2,"咖啡")).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getStatus().value()).isEqualTo(503));
        status.set(500);assertThatThrownBy(()->service().chat(2,"咖啡")).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getStatus().value()).isEqualTo(502));
    }
    @Test void malformedAndEmptyModelResponsesAreRejected(){response.set("{}");assertThatThrownBy(()->service().chat(2,"咖啡")).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getStatus().value()).isEqualTo(502));response.set("not json");assertThatThrownBy(()->service().chat(2,"咖啡")).isInstanceOf(BusinessException.class);}
    @Test void unavailableProviderDoesNotExposeConnectionDetails(){server.stop(0);assertThatThrownBy(()->service().chat(2,"咖啡")).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getMessage()).doesNotContain(base));}
    @Test void slowProviderTimesOutAndInvalidQuestionsAreNotSent(){status.set(599);assertThatThrownBy(()->service().chat(2,"咖啡")).isInstanceOfSatisfying(BusinessException.class,e->assertThat(e.getStatus().value()).isEqualTo(504));payload.set(null);assertThatThrownBy(()->service().chat(2,"a".repeat(501))).isInstanceOf(BusinessException.class);assertThatThrownBy(()->service().chat(2,"13800138000")).isInstanceOf(BusinessException.class);assertThat(payload.get()).isNull();}
}
