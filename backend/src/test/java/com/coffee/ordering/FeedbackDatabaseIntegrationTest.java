package com.coffee.ordering;

import com.coffee.ordering.entity.Account;
import com.coffee.ordering.security.JwtService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="app.ai.enabled=false")
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named="COFFEE_DB_TESTS",matches="true")
class FeedbackDatabaseIntegrationTest {
    @Autowired MockMvc mvc; @Autowired JdbcTemplate db; @Autowired JwtService jwt; @Autowired ObjectMapper json;
    String user,other,admin;
    @BeforeEach void tokens(){user=token(2L,"USER");other=token(3L,"USER");admin=token(1L,"ADMIN");}
    String token(long id,String role){Account a=new Account();a.setId(id);a.setRole(role);return "Bearer "+jwt.issue(a);}
    long order(String status,String created) {
        String key=UUID.randomUUID().toString();
        db.update("INSERT INTO order_info(order_no,user_id,request_id,request_hash,goods_amount,delivery_fee,total_amount,status,address_snapshot,created_at) VALUES(?,2,?,REPEAT('a',64),24,3,27,?,CAST(? AS JSON),?)","P4"+key.replace("-",""),key,status,"{}",created);
        long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        db.update("INSERT INTO order_item(order_id,product_id,product_name,product_image,unit_price,quantity,line_amount,spec_snapshot) VALUES(?,2,'测试拿铁','',24,1,24,'[]')",id);return id;
    }
    @Test void onlyOwnerOfCompletedOrderCanCommentOnceAndVisibilityIsAdminControlled() throws Exception {
        long completed=order("COMPLETED","2026-12-15 12:00:00"),pending=order("PENDING","2026-12-15 12:00:00");String content="{\"score\":5,\"content\":\"咖啡口味不错\"}";
        mvc.perform(post("/api/orders/"+pending+"/comment").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content(content)).andExpect(status().isConflict());
        mvc.perform(post("/api/orders/"+completed+"/comment").header("Authorization",other).contentType(MediaType.APPLICATION_JSON).content(content)).andExpect(status().isNotFound());
        String response=mvc.perform(post("/api/orders/"+completed+"/comment").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content(content)).andExpect(status().isOk()).andExpect(jsonPath("$.data.createdAt").value(org.hamcrest.Matchers.endsWith("+08:00"))).andReturn().getResponse().getContentAsString();
        long comment=json.readTree(response).path("data").path("id").asLong();
        mvc.perform(post("/api/orders/"+completed+"/comment").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content(content)).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM product_comment WHERE order_id=?",Integer.class,completed)).isEqualTo(1);
        mvc.perform(get("/api/products/2/comments")).andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value("1"));
        mvc.perform(put("/api/admin/comments/"+comment+"/visibility").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}")).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/comments/"+comment+"/visibility").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content("{\"visible\":false}")).andExpect(status().isOk());
        mvc.perform(get("/api/products/2/comments")).andExpect(jsonPath("$.data.total").value("0"));
        mvc.perform(get("/api/orders/"+completed+"/comment").header("Authorization",user)).andExpect(status().isOk());
        mvc.perform(get("/api/orders/"+completed+"/comment").header("Authorization",other)).andExpect(status().isNotFound());
    }
    @Test void messagesAndRepliesRemainIsolated() throws Exception {
        String response=mvc.perform(post("/api/messages").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"希望增加低因咖啡\"}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long id=json.readTree(response).path("data").path("id").asLong();
        mvc.perform(get("/api/messages/mine").header("Authorization",other)).andExpect(jsonPath("$.data.total").value("0"));
        mvc.perform(put("/api/admin/messages/"+id+"/reply").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"冒充管理员\"}")).andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/messages/"+id+"/reply").header("Authorization",admin).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"谢谢建议，已记录。\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/messages/mine").header("Authorization",user)).andExpect(jsonPath("$.data.records[0].replyContent").value("谢谢建议，已记录。"));
        mvc.perform(post("/api/messages").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"   \"}")).andExpect(status().isBadRequest());
    }
    @Test void statsExcludeCancelledAmountsAndUseCreationDateForAllMetrics() throws Exception {
        order("PENDING","2026-12-15 12:00:00");order("COMPLETED","2026-12-15 12:00:00");order("CANCELLED","2026-12-15 12:00:00");order("COMPLETED","2026-12-14 12:00:00");
        mvc.perform(get("/api/admin/stats?from=2026-12-15&to=2026-12-15").header("Authorization",admin)).andExpect(status().isOk()).andExpect(jsonPath("$.data.orderCount").value("3")).andExpect(jsonPath("$.data.completedAmount").value("27.00")).andExpect(jsonPath("$.data.orderAmount").value("54.00")).andExpect(jsonPath("$.data.topProducts[0].quantity").value("1"));
        mvc.perform(get("/api/admin/stats?from=nonsense").header("Authorization",admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/stats?from=2027-01-01&to=2026-01-01").header("Authorization",admin)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/stats").header("Authorization",user)).andExpect(status().isForbidden());
    }
    @Test void chatAuthenticationValidationAndDisabledFallbackDoNotBlockCatalog() throws Exception {
        mvc.perform(post("/api/ai/chat").contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"拿铁是什么\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ai/chat").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"   \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/ai/chat").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"我的手机号13800138000\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/ai/chat").header("Authorization",user).contentType(MediaType.APPLICATION_JSON).content("{\"question\":\"拿铁和澳白有什么区别\"}")).andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value(50304));
        mvc.perform(get("/api/products")).andExpect(status().isOk());
    }
}
