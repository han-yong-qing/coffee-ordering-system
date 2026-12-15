package com.coffee.ordering;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.coffee.ordering.service.WechatClient;
import java.util.*;
import java.nio.charset.StandardCharsets;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.when;

/** 显式 COFFEE_DB_TESTS=true 时使用本地 MySQL，每个测试事务回滚。 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@EnabledIfEnvironmentVariable(named="COFFEE_DB_TESTS",matches="true")
class CatalogDatabaseIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @MockitoBean WechatClient wechat;

    private String login() throws Exception {
        return body(mvc.perform(post("/api/admin/auth/login").contentType("application/json")
                .content("{\"username\":\"admin\",\"password\":\"CoffeeDev2026!\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8))
                .path("data").path("token").asText();
    }
    private JsonNode body(String value) throws Exception { return json.readTree(value); }
    private long category(String token) throws Exception {
        return body(mvc.perform(post("/api/admin/categories").header("Authorization","Bearer "+token)
                .contentType("application/json").content("{\"name\":\"事务测试分类\",\"sort\":99,\"status\":1}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("id").asLong();
    }
    private Map<String,Object> product(long category) {
        Map<String,Object> value=new LinkedHashMap<>();
        value.put("categoryId",category);value.put("name","事务测试拿铁");value.put("price","24.00");value.put("stock",50);
        value.put("imageUrl","/assets/coffee-placeholder.svg");value.put("description","测试后事务回滚");value.put("status",1);
        value.put("isNew",true);value.put("isRecommended",true);value.put("sort",1);value.put("version",0);
        value.put("specs",List.of(Map.of("groupCode","SIZE","groupName","杯型","optionName","标准杯","priceDelta","0.00","required",true,"defaultOption",true,"status",1,"sort",0)));
        return value;
    }
    private long createProduct(String token,Map<String,Object> value) throws Exception {
        return body(mvc.perform(post("/api/admin/products").header("Authorization","Bearer "+token)
                .contentType("application/json").content(json.writeValueAsString(value)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("id").asLong();
    }
    @Test void loginReturnsOnlyPublicAccountFieldsAndChecksDisabledAccount() throws Exception {
        String token=login();
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.role").value("ADMIN"))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist()).andExpect(jsonPath("$.data.openid").doesNotExist());
        db.update("UPDATE sys_user SET status=0 WHERE id=1");
        mvc.perform(get("/api/admin/categories").header("Authorization","Bearer "+token)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/auth/login").contentType("application/json")
                .content("{\"username\":\"admin\",\"password\":\"CoffeeDev2026!\"}"))
                .andExpect(status().isUnauthorized());
    }
    @Test void malformedTokenWrongPasswordAndMissingAuthenticationAreRejected() throws Exception {
        mvc.perform(post("/api/admin/auth/login").contentType("application/json").content("{\"username\":\"admin\",\"password\":\"incorrect\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/categories")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40100));
    }
    @Test void developerLoginAlwaysMapsToOneOrdinaryUser() throws Exception {
        JsonNode first=body(mvc.perform(post("/api/auth/dev-login").contentType("application/json")
                .content("{\"userId\":1,\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.user.id").value("2"))
                .andReturn().getResponse().getContentAsString());
        String token=first.path("data").path("token").asText();
        mvc.perform(get("/api/admin/products").header("Authorization","Bearer "+token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").header("Authorization","Bearer "+token)).andExpect(jsonPath("$.data.role").value("USER"));
    }
    @Test void categoryCannotBeDeletedWithLiveProductsAndDisabledCategoryHidesThem() throws Exception {
        String token=login();long cat=category(token);long id=createProduct(token,product(cat));
        mvc.perform(delete("/api/admin/categories/"+cat).header("Authorization","Bearer "+token)).andExpect(status().isConflict());
        mvc.perform(put("/api/admin/categories/"+cat).header("Authorization","Bearer "+token).contentType("application/json")
                .content("{\"name\":\"已停用分类\",\"sort\":99,\"status\":0}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/products/"+id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/products").param("categoryId",Long.toString(cat))).andExpect(jsonPath("$.data.total").value("0"));
        mvc.perform(get("/api/admin/products/"+id).header("Authorization","Bearer "+token)).andExpect(status().isOk());
    }
    @Test void productUpdatePreservesSpecIdsAndDetectsStaleVersion() throws Exception {
        String token=login();long cat=category(token);long id=createProduct(token,product(cat));
        JsonNode detail=body(mvc.perform(get("/api/admin/products/"+id).header("Authorization","Bearer "+token))
                .andReturn().getResponse().getContentAsString()).path("data");
        long specId=detail.path("specs").get(0).path("id").asLong();
        Map<String,Object> update=json.convertValue(detail,Map.class);update.put("price","26.00");
        mvc.perform(put("/api/admin/products/"+id).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(update)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/products/"+id)).andExpect(jsonPath("$.data.price").value("26.00"))
                .andExpect(jsonPath("$.data.specs[0].id").value(Long.toString(specId)));
        mvc.perform(put("/api/admin/products/"+id).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(update)))
                .andExpect(status().isConflict());
    }
    @Test void invalidStockPriceAndRequiredSpecGroupAreRejected() throws Exception {
        String token=login();long cat=category(token);Map<String,Object> value=product(cat);
        value.put("stock",-1);
        mvc.perform(post("/api/admin/products").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(value))).andExpect(status().isBadRequest());
        value.put("stock",50);value.put("price","-0.01");
        mvc.perform(post("/api/admin/products").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(value))).andExpect(status().isBadRequest());
        value.put("price","24.00");value.put("specs",List.of(Map.of("groupCode","SIZE","groupName","杯型","optionName","标准杯","priceDelta","0.00","required",true,"defaultOption",false,"status",1,"sort",0)));
        mvc.perform(post("/api/admin/products").header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(value)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(40003));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM product WHERE category_id=?",Long.class,cat)).isZero();
    }
    @Test void unpublishedProductsAndTheirBannersDisappearFromPublicEndpoints() throws Exception {
        String token=login();long cat=category(token);Map<String,Object> value=product(cat);long id=createProduct(token,value);
        String banner=json.writeValueAsString(Map.of("title","测试轮播","imageUrl","/assets/coffee-placeholder.svg","linkType","PRODUCT","productId",id,"sort",1,"status",1));
        long bannerId=body(mvc.perform(post("/api/admin/banners").header("Authorization","Bearer "+token).contentType("application/json").content(banner))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data").path("id").asLong();
        value.put("status",0);
        mvc.perform(put("/api/admin/products/"+id).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(value))).andExpect(status().isOk());
        mvc.perform(get("/api/products/"+id)).andExpect(status().isNotFound());
        JsonNode publicBanners=body(mvc.perform(get("/api/banners")).andReturn().getResponse().getContentAsString()).path("data");
        for(JsonNode item:publicBanners) assertThat(item.path("id").asLong()).isNotEqualTo(bannerId);
    }
    @Test void invalidImageUploadIsRejectedEvenWithAnImageFileName() throws Exception {
        String token=login();
        MockMultipartFile file=new MockMultipartFile("file","../../escape.png","image/png","not an image".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/admin/uploads").file(file).header("Authorization","Bearer "+token))
                .andExpect(status().isBadRequest());
    }
    @Test void publicQueriesEscapeWildcardsAndValidatePagination() throws Exception {
        mvc.perform(get("/api/products").param("keyword","%_"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.total").value("0"));
        mvc.perform(get("/api/products").param("size","101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("page","0")).andExpect(status().isBadRequest());
    }

    @Test void wechatExchangeCreatesOneUserAndReusesItWithoutExposingSessionSecrets() throws Exception {
        when(wechat.exchange("unit-test-wechat-code")).thenReturn("unit_test_openid_transaction");
        String payload="{\"code\":\"unit-test-wechat-code\"}";
        JsonNode first=body(mvc.perform(post("/api/auth/wx-login").contentType("application/json").content(payload))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode second=body(mvc.perform(post("/api/auth/wx-login").contentType("application/json").content(payload))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(first.path("data").path("user").path("id").asText())
                .isEqualTo(second.path("data").path("user").path("id").asText());
        assertThat(first.path("data").has("openid")).isFalse();
        assertThat(first.path("data").has("session_key")).isFalse();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM sys_user WHERE openid='unit_test_openid_transaction'",Long.class)).isEqualTo(1L);
    }

    @Test
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void specBelongingToAnotherProductRollsBackTheWholeEdit() throws Exception {
        // 不包裹测试事务，实际观察 Service 请求事务结束后的回滚结果。
        String token=login();long cat=category(token);Long id=null;
        try {
            id=createProduct(token,product(cat));
            Map<String,Object> value=product(cat);value.put("price","99.00");
            var foreignSpec=new LinkedHashMap<String,Object>((Map<String,Object>)((List<?>)value.get("specs")).get(0));
            foreignSpec.put("id",6L);value.put("specs",List.of(foreignSpec));
            mvc.perform(put("/api/admin/products/"+id).header("Authorization","Bearer "+token).contentType("application/json").content(json.writeValueAsString(value)))
                    .andExpect(status().isBadRequest());
            mvc.perform(get("/api/products/"+id)).andExpect(jsonPath("$.data.price").value("24.00"))
                    .andExpect(jsonPath("$.data.version").value(0));
        } finally {
            if(id!=null) { db.update("DELETE FROM product_spec WHERE product_id=?",id);db.update("DELETE FROM product WHERE id=?",id); }
            db.update("DELETE FROM product_category WHERE id=?",cat);
        }
    }
}
