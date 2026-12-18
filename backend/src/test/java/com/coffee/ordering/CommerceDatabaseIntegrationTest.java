package com.coffee.ordering;

import com.coffee.ordering.entity.Account;
import com.coffee.ordering.security.JwtService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named="COFFEE_DB_TESTS",matches="true")
class CommerceDatabaseIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired JwtService jwt;
    private String userToken,otherToken,adminToken;
    private long addressId;
    private List<Long> latteSpecs;

    @BeforeEach void setUp(TestInfo testInfo) throws Exception {
        if(testInfo.getTestMethod().map(m->m.getName().equals("simultaneousCheckoutsCannotOversellTheLastUnit")).orElse(false)) return;
        Account user=new Account();user.setId(2L);user.setRole("USER");userToken=jwt.issue(user);
        Account other=new Account();other.setId(3L);other.setRole("USER");otherToken=jwt.issue(other);
        mvc.perform(post("/api/admin/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"CoffeeDev2026!\"}"))
                .andExpect(status().isOk()).andDo(r->adminToken=body(r.getResponse().getContentAsString()).path("data").path("token").asText());
        String address="{\"contactName\":\"林同学\",\"phone\":\"13800138000\",\"province\":\"河南省\",\"city\":\"郑州市\",\"district\":\"金水区\",\"detailAddress\":\"测试街道 1 号\",\"isDefault\":true}";
        mvc.perform(post("/api/addresses").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(address))
                .andExpect(status().isOk()).andDo(r->addressId=body(r.getResponse().getContentAsString()).path("data").path("id").asLong());
        latteSpecs=db.query("SELECT id FROM product_spec WHERE product_id=2 AND is_default=1 AND status=1 ORDER BY group_code",(rs,n)->rs.getLong(1));
        assertThat(latteSpecs).hasSize(2);
    }
    private JsonNode body(String value) throws Exception { return json.readTree(value); }
    private String addLatte(int quantity) throws Exception {
        String request=json.writeValueAsString(Map.of("productId",2,"specOptionIds",latteSpecs,"quantity",quantity));
        return mvc.perform(post("/api/cart/items").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    private record Checkout(long cartId,String quoteId,String submitJson) { }
    private Checkout prepareCheckout(String requestId,int quantity) throws Exception {
        JsonNode cart=body(addLatte(quantity));long cartId=cart.path("data").path("items").get(0).path("id").asLong();
        String preview="{\"addressId\":\""+addressId+"\",\"cartItemIds\":[\""+cartId+"\"],\"remark\":\"无糖浆\"}";
        String response=mvc.perform(post("/api/orders/preview").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(preview))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode quote=body(response).path("data");
        assertThat(quote.path("totalAmount").asText()).isEqualTo(new java.math.BigDecimal("24.00").multiply(java.math.BigDecimal.valueOf(quantity)).add(new java.math.BigDecimal("3.00")).toPlainString());
        String submit=json.writeValueAsString(Map.of("addressId",addressId,"cartItemIds",List.of(cartId),"requestId",requestId,
                "quoteId",quote.path("quoteId").asText(),"remark","无糖浆"));
        return new Checkout(cartId,quote.path("quoteId").asText(),submit);
    }
    @Test void addressDefaultIsExclusiveAndRecordsAreIsolated() throws Exception {
        String second="{\"contactName\":\"王同学\",\"phone\":\"13900139000\",\"province\":\"河南省\",\"city\":\"郑州市\",\"district\":\"中原区\",\"detailAddress\":\"另一条街 2 号\",\"isDefault\":true}";
        String created=mvc.perform(post("/api/addresses").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(second))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long secondId=body(created).path("data").path("id").asLong();
        JsonNode addresses=body(mvc.perform(get("/api/addresses").header("Authorization","Bearer "+userToken)).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(addresses).hasSize(2);assertThat(addresses.get(0).path("isDefault").asBoolean()).isTrue();
        mvc.perform(get("/api/addresses").header("Authorization","Bearer "+otherToken)).andExpect(jsonPath("$.data.length()").value(0));
        mvc.perform(put("/api/addresses/"+secondId+"/default").header("Authorization","Bearer "+otherToken)).andExpect(status().isNotFound());
        mvc.perform(put("/api/addresses/"+addressId+"/default").header("Authorization","Bearer "+userToken)).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM user_address WHERE user_id=2 AND deleted=0 AND is_default=1",Integer.class)).isEqualTo(1);
    }
    @Test void cartMergesOnlyIdenticalSpecsAndRejectsOtherUsersAndInvalidOptions() throws Exception {
        JsonNode first=body(addLatte(2));long itemId=first.path("data").path("items").get(0).path("id").asLong();
        JsonNode second=body(addLatte(3));assertThat(second.path("data").path("items")).hasSize(1);
        assertThat(second.path("data").path("items").get(0).path("quantity").asInt()).isEqualTo(5);
        assertThat(second.path("data").path("goodsAmount").asText()).isEqualTo("120.00");
        mvc.perform(put("/api/cart/items/"+itemId).header("Authorization","Bearer "+otherToken).contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":1}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/cart/items").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"productId\":2,\"specOptionIds\":["+latteSpecs.get(0)+","+latteSpecs.get(0)+"],\"quantity\":1}"))
                .andExpect(status().isBadRequest());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM cart_item WHERE user_id=2",Integer.class)).isEqualTo(1);
    }
    @Test void previewDoesNotReserveStockAndCreateIsIdempotentAndSnapshotBased() throws Exception {
        Checkout checkout=prepareCheckout("checkout-idem-001",2);
        assertThat(db.queryForObject("SELECT stock FROM product WHERE id=2",Integer.class)).isEqualTo(100);
        var result=mvc.perform(post("/api/orders").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(checkout.submitJson()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.totalAmount").value("51.00"))
                .andExpect(jsonPath("$.data.address.phone").value("13800138000"))
                .andReturn().getResponse().getContentAsString();
        JsonNode order=body(result).path("data");long orderId=order.path("id").asLong();
        assertThat(order.path("createdAt").asText()).endsWith("+08:00");
        mvc.perform(get("/api/orders").header("Authorization","Bearer "+userToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].address.phone").value("138****8000"))
                .andExpect(jsonPath("$.data.records[0].address.fullAddress").isEmpty());
        mvc.perform(get("/api/admin/orders").header("Authorization","Bearer "+adminToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].address.phone").value("138****8000"));
        assertThat(db.queryForObject("SELECT stock FROM product WHERE id=2",Integer.class)).isEqualTo(98);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM cart_item WHERE id=?",Integer.class,checkout.cartId())).isZero();
        mvc.perform(post("/api/orders").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(checkout.submitJson()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.id").value(Long.toString(orderId)));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM order_info WHERE user_id=2 AND request_id='checkout-idem-001'",Integer.class)).isEqualTo(1);
        db.update("UPDATE product SET name='当前新名称',price=99.00 WHERE id=2");
        mvc.perform(get("/api/orders/"+orderId).header("Authorization","Bearer "+userToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items[0].productName").value("醇香拿铁"))
                .andExpect(jsonPath("$.data.items[0].unitPrice").value("24.00"));
        mvc.perform(get("/api/orders/"+orderId).header("Authorization","Bearer "+otherToken)).andExpect(status().isNotFound());
    }
    @Test void staleQuoteAndOutOfStockDoNotCreatePartialOrders() throws Exception {
        Checkout checkout=prepareCheckout("checkout-stale-001",1);
        db.update("UPDATE product SET price=25.00 WHERE id=2");
        mvc.perform(post("/api/orders").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(checkout.submitJson()))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(40902));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM order_info WHERE request_id='checkout-stale-001'",Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT stock FROM product WHERE id=2",Integer.class)).isEqualTo(100);
        db.update("UPDATE product SET price=24.00,stock=0 WHERE id=2");
        mvc.perform(post("/api/cart/items").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("productId",2,"specOptionIds",latteSpecs,"quantity",1))))
                .andExpect(status().isConflict());
    }
    @Test void cancellationRestoresStockExactlyOnceAndRejectsIllegalTransitions() throws Exception {
        Checkout checkout=prepareCheckout("checkout-cancel-001",3);
        JsonNode created=body(mvc.perform(post("/api/orders").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(checkout.submitJson()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        long orderId=created.path("id").asLong();assertThat(db.queryForObject("SELECT stock FROM product WHERE id=2",Integer.class)).isEqualTo(97);
        mvc.perform(post("/api/orders/"+orderId+"/cancel").header("Authorization","Bearer "+otherToken).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/"+orderId+"/cancel").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"地址填写错误\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("CANCELLED"));
        assertThat(db.queryForObject("SELECT stock FROM product WHERE id=2",Integer.class)).isEqualTo(100);
        mvc.perform(post("/api/orders/"+orderId+"/cancel").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT stock FROM product WHERE id=2",Integer.class)).isEqualTo(100);
    }
    @Test void adminProgressesOrderAndUserConfirmsReceiptToCompleteSales() throws Exception {
        Checkout checkout=prepareCheckout("checkout-flow-001",2);
        long id=body(mvc.perform(post("/api/orders").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content(checkout.submitJson()))
                .andReturn().getResponse().getContentAsString()).path("data").path("id").asLong();
        mvc.perform(put("/api/admin/orders/"+id+"/status").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERING\",\"note\":\"直接跳过\"}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/admin/orders/"+id+"/status").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PREPARING\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/orders/"+id+"/status").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PREPARING\",\"note\":\"开始制作\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("PREPARING"));
        mvc.perform(post("/api/orders/"+id+"/cancel").header("Authorization","Bearer "+userToken).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        mvc.perform(put("/api/admin/orders/"+id+"/status").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERING\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/admin/orders/"+id+"/status").header("Authorization","Bearer "+adminToken).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/orders/"+id+"/confirm").header("Authorization","Bearer "+userToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.status").value("COMPLETED"));
        assertThat(db.queryForObject("SELECT sales FROM product WHERE id=2",Integer.class)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM order_status_log WHERE order_id=?",Integer.class,id)).isEqualTo(5);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void simultaneousCheckoutsCannotOversellTheLastUnit() throws Exception {
        long originalStock=db.queryForObject("SELECT stock FROM product WHERE id=1",Long.class);
        int originalSales=db.queryForObject("SELECT sales FROM product WHERE id=1",Integer.class);
        long firstUser=0,secondUser=0,firstAddress=0,secondAddress=0,firstCart=0,secondCart=0;
        var executor=Executors.newFixedThreadPool(2);
        try {
            for(int i=0;i<2;i++) {
                String openid="stage3_stock_race_"+UUID.randomUUID().toString().replace("-","");
                db.update("INSERT INTO sys_user(openid,nickname,role,status) VALUES(?,?,'USER',1)",openid,"并发测试用户"+i);
                long userId=db.queryForObject("SELECT id FROM sys_user WHERE openid=?",Long.class,openid);
                if(i==0) firstUser=userId;else secondUser=userId;
                db.update("INSERT INTO user_address(user_id,contact_name,phone,province,city,district,detail_address,is_default) VALUES(?,?,?,?,?,?,?,1)",userId,"并发测试","13800138000","河南省","郑州市","金水区","并发测试地址"+i);
                long addressId=db.queryForObject("SELECT id FROM user_address WHERE user_id=?",Long.class,userId);
                if(i==0) firstAddress=addressId;else secondAddress=addressId;
                long option=db.queryForObject("SELECT id FROM product_spec WHERE product_id=1 AND status=1 AND is_required=1 AND is_default=1",Long.class);
                String optionJson="["+option+"]";
                String specKey=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(optionJson.getBytes(StandardCharsets.UTF_8)));
                db.update("INSERT INTO cart_item(user_id,product_id,spec_key,spec_option_ids,quantity) VALUES(?,1,CAST(? AS CHAR),CAST(? AS JSON),1)",userId,specKey,optionJson);
                long cartId=db.queryForObject("SELECT id FROM cart_item WHERE user_id=?",Long.class,userId);
                if(i==0) firstCart=cartId;else secondCart=cartId;
            }
            db.update("UPDATE product SET stock=1 WHERE id=1");
            Account a=new Account();a.setId(firstUser);a.setRole("USER");String tokenA=jwt.issue(a);
            Account b=new Account();b.setId(secondUser);b.setRole("USER");String tokenB=jwt.issue(b);
            String quoteA=previewQuote(tokenA,firstAddress,firstCart);
            String quoteB=previewQuote(tokenB,secondAddress,secondCart);
            String submitA=checkoutJson(firstAddress,firstCart,"stock-race-a-"+UUID.randomUUID(),quoteA);
            String submitB=checkoutJson(secondAddress,secondCart,"stock-race-b-"+UUID.randomUUID(),quoteB);
            final String finalA=submitA,finalB=submitB;
            Future<Integer> aResult=executor.submit(()->mvc.perform(post("/api/orders").header("Authorization","Bearer "+tokenA).contentType(MediaType.APPLICATION_JSON).content(finalA)).andReturn().getResponse().getStatus());
            Future<Integer> bResult=executor.submit(()->mvc.perform(post("/api/orders").header("Authorization","Bearer "+tokenB).contentType(MediaType.APPLICATION_JSON).content(finalB)).andReturn().getResponse().getStatus());
            List<Integer> statuses=List.of(aResult.get(10,TimeUnit.SECONDS),bResult.get(10,TimeUnit.SECONDS));
            assertThat(statuses.stream().filter(s->s==200).count()).isEqualTo(1);
            assertThat(statuses.stream().filter(s->s==409).count()).isEqualTo(1);
            assertThat(db.queryForObject("SELECT stock FROM product WHERE id=1",Integer.class)).isZero();
            assertThat(db.queryForObject("SELECT COUNT(*) FROM order_info WHERE user_id IN (?,?)",Integer.class,firstUser,secondUser)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            List<Long> orders=db.query("SELECT id FROM order_info WHERE user_id IN (?,?)",(rs,n)->rs.getLong(1),firstUser,secondUser);
            for(Long id:orders) { db.update("DELETE FROM order_status_log WHERE order_id=?",id);db.update("DELETE FROM order_item WHERE order_id=?",id);db.update("DELETE FROM order_info WHERE id=?",id); }
            if(firstUser>0) { db.update("DELETE FROM cart_item WHERE user_id=?",firstUser);db.update("DELETE FROM user_address WHERE user_id=?",firstUser);db.update("DELETE FROM sys_user WHERE id=?",firstUser); }
            if(secondUser>0) { db.update("DELETE FROM cart_item WHERE user_id=?",secondUser);db.update("DELETE FROM user_address WHERE user_id=?",secondUser);db.update("DELETE FROM sys_user WHERE id=?",secondUser); }
            db.update("UPDATE product SET stock=?,sales=? WHERE id=1",originalStock,originalSales);
        }
    }
    private String previewQuote(String token,long address,long cart) throws Exception {
        String jsonBody=json.writeValueAsString(Map.of("addressId",address,"cartItemIds",List.of(cart),"remark",""));
        return body(mvc.perform(post("/api/orders/preview").header("Authorization","Bearer "+token).contentType(MediaType.APPLICATION_JSON).content(jsonBody))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("quoteId").asText();
    }
    private String checkoutJson(long address,long cart,String requestId,String quoteId) throws Exception {
        return json.writeValueAsString(Map.of("addressId",address,"cartItemIds",List.of(cart),"requestId",requestId,"quoteId",quoteId,"remark",""));
    }
}
