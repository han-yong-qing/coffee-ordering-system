package com.coffee.ordering.repository;

import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.dto.CatalogDto.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import java.math.RoundingMode;
import java.util.*;

@Repository
public class CatalogRepository {
    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    public CatalogRepository(JdbcTemplate db) { this.db=db; this.named=new NamedParameterJdbcTemplate(db); }
    private static final RowMapper<CategoryView> CATEGORY=(r,n)->new CategoryView(r.getLong("id"),r.getString("name"),r.getInt("sort"),r.getInt("status"));
    private static final RowMapper<ProductView> PRODUCT=(r,n)->new ProductView(r.getLong("id"),r.getLong("category_id"),r.getString("category_name"),
            r.getString("name"),r.getBigDecimal("price").setScale(2,RoundingMode.UNNECESSARY),r.getInt("stock"),r.getString("image_url"),
            r.getString("description"),r.getInt("status"),r.getBoolean("is_new"),r.getBoolean("is_recommended"),r.getInt("sales"),
            r.getInt("sort"),r.getInt("version"),List.of());
    private static final RowMapper<SpecInput> SPEC=(r,n)->new SpecInput(r.getLong("id"),r.getString("group_code"),r.getString("group_name"),
            r.getString("option_name"),r.getBigDecimal("price_delta").setScale(2),r.getBoolean("is_required"),r.getBoolean("is_default"),r.getInt("status"),r.getInt("sort"));
    private static final RowMapper<BannerView> BANNER=(r,n)->new BannerView(r.getLong("id"),r.getString("title"),r.getString("image_url"),
            r.getString("link_type"),r.getObject("product_id",Long.class),r.getInt("sort"),r.getInt("status"));
    public List<CategoryView> categories(boolean admin) {
        return db.query("SELECT * FROM product_category WHERE deleted=0"+(admin?"":" AND status=1")+" ORDER BY sort,id",CATEGORY);
    }
    public CategoryView category(long id, boolean lock) {
        return one(db.query("SELECT * FROM product_category WHERE id=? AND deleted=0"+(lock?" FOR UPDATE":""),CATEGORY,id));
    }
    public long createCategory(CategoryInput in) {
        return insert("INSERT INTO product_category(name,sort,status) VALUES(:name,:sort,:status)",
                Map.of("name",in.name().trim(),"sort",in.sort(),"status",in.status()));
    }
    public void updateCategory(long id,CategoryInput in) { db.update("UPDATE product_category SET name=?,sort=?,status=? WHERE id=? AND deleted=0",in.name().trim(),in.sort(),in.status(),id); }
    public void deleteCategory(long id) {
        if (db.queryForObject("SELECT COUNT(*) FROM product WHERE category_id=? AND deleted=0",Long.class,id)>0)
            throw new BusinessException(HttpStatus.CONFLICT,40901,"分类下仍有商品，请先调整商品分类");
        db.update("UPDATE product_category SET deleted=1,status=0 WHERE id=?",id);
    }
    public PageView<ProductView> products(boolean admin,int page,int size,String keyword,Long categoryId,Integer status,String feature) {
        var args=new MapSqlParameterSource();
        String from=" FROM product p JOIN product_category c ON c.id=p.category_id WHERE p.deleted=0";
        if (!admin) from+=" AND p.status=1 AND c.status=1 AND c.deleted=0";
        if (keyword!=null && !keyword.isBlank()) {
            from+=" AND p.name LIKE :keyword ESCAPE '!'";
            args.addValue("keyword","%"+keyword.trim().replace("!","!!").replace("%","!%").replace("_","!_")+"%");
        }
        if (categoryId!=null) { from+=" AND p.category_id=:category"; args.addValue("category",categoryId); }
        if (admin && status!=null) { from+=" AND p.status=:status"; args.addValue("status",status); }
        if ("new".equals(feature)) from+=" AND p.is_new=1";
        if ("recommended".equals(feature)) from+=" AND p.is_recommended=1";
        long total=Objects.requireNonNull(named.queryForObject("SELECT COUNT(*)"+from,args,Long.class));
        args.addValue("limit",size).addValue("offset",(page-1)*size);
        return new PageView<>(named.query("SELECT p.*,c.name category_name"+from+" ORDER BY p.sort,p.id LIMIT :limit OFFSET :offset",args,PRODUCT),total,page,size);
    }
    public ProductView product(long id,boolean admin) {
        String sql="SELECT p.*,c.name category_name FROM product p JOIN product_category c ON c.id=p.category_id WHERE p.id=? AND p.deleted=0";
        if (!admin) sql+=" AND p.status=1 AND c.status=1 AND c.deleted=0";
        ProductView value=one(db.query(sql,PRODUCT,id));
        return value.withSpecs(db.query("SELECT * FROM product_spec WHERE product_id=?"+(admin?"":" AND status=1")+" ORDER BY sort,id",SPEC,id));
    }
    public void lockProduct(long id) {
        if (db.queryForList("SELECT id FROM product WHERE id=? AND deleted=0 FOR UPDATE",id).isEmpty()) notFound();
    }
    public long createProduct(ProductInput in) {
        return insert("INSERT INTO product(category_id,name,price,stock,image_url,description,status,is_new,is_recommended,sort) VALUES(:category,:name,:price,:stock,:image,:description,:status,:new,:recommended,:sort)",productArgs(in));
    }
    public void updateProduct(long id,ProductInput in) {
        var args=new MapSqlParameterSource(productArgs(in)).addValue("id",id).addValue("version",in.version());
        if (in.version()==null || named.update("UPDATE product SET category_id=:category,name=:name,price=:price,stock=:stock,image_url=:image,description=:description,status=:status,is_new=:new,is_recommended=:recommended,sort=:sort,version=version+1 WHERE id=:id AND deleted=0 AND version=:version",args)!=1)
            throw new BusinessException(HttpStatus.CONFLICT,40902,"商品已被修改，请刷新后重试");
    }
    public void deleteProduct(long id) {
        db.update("UPDATE product SET deleted=1,status=0,version=version+1 WHERE id=? AND deleted=0",id);
        db.update("UPDATE banner SET status=0 WHERE product_id=?",id);
    }
    private Map<String,Object> productArgs(ProductInput in) {
        Map<String,Object> args=new HashMap<>();
        args.put("category",in.categoryId());args.put("name",in.name().trim());args.put("price",in.price());args.put("stock",in.stock());
        args.put("image",in.imageUrl());args.put("description",in.description().trim());args.put("status",in.status());
        args.put("new",in.isNew());args.put("recommended",in.isRecommended());args.put("sort",in.sort());return args;
    }
    public void saveSpecs(long productId,List<SpecInput> specs) {
        List<Long> existing=db.queryForList("SELECT id FROM product_spec WHERE product_id=?",Long.class,productId);
        Set<Long> retained=new HashSet<>();
        for(SpecInput spec:specs) if(spec.id()!=null) {
            if(!existing.contains(spec.id()) || !retained.add(spec.id()))
                throw new BusinessException(HttpStatus.BAD_REQUEST,40003,"规格编号不属于当前商品或重复");
        }
        // 暂存唯一字段以允许选项互换名称，同时保留未删除选项的稳定 ID。
        db.update("UPDATE product_spec SET status=0,is_default=0,option_name=CONCAT('__editing_',id) WHERE product_id=?",productId);
        for(Long old:existing) if(!retained.contains(old)) db.update("DELETE FROM product_spec WHERE id=? AND product_id=?",old,productId);
        for(SpecInput spec:specs) {
            if(spec.id()==null) db.update("INSERT INTO product_spec(product_id,group_code,group_name,option_name,price_delta,is_required,is_default,status,sort) VALUES(?,?,?,?,?,?,?,?,?)",
                    productId,spec.groupCode(),spec.groupName().trim(),spec.optionName().trim(),spec.priceDelta(),spec.required(),spec.defaultOption(),spec.status(),spec.sort());
            else db.update("UPDATE product_spec SET group_code=?,group_name=?,option_name=?,price_delta=?,is_required=?,is_default=?,status=?,sort=? WHERE id=? AND product_id=?",
                    spec.groupCode(),spec.groupName().trim(),spec.optionName().trim(),spec.priceDelta(),spec.required(),spec.defaultOption(),spec.status(),spec.sort(),spec.id(),productId);
        }
    }
    public List<BannerView> banners(boolean admin) {
        return db.query("SELECT b.* FROM banner b WHERE 1=1"+(admin?"":" AND b.status=1 AND (b.link_type='NONE' OR EXISTS (SELECT 1 FROM product p JOIN product_category c ON c.id=p.category_id WHERE p.id=b.product_id AND p.deleted=0 AND p.status=1 AND c.deleted=0 AND c.status=1))")+" ORDER BY b.sort,b.id",BANNER);
    }
    public long createBanner(BannerInput in) {
        return insert("INSERT INTO banner(title,image_url,link_type,product_id,sort,status) VALUES(:title,:image,:type,:product,:sort,:status)",bannerArgs(in));
    }
    public void updateBanner(long id,BannerInput in) {
        if(db.queryForList("SELECT id FROM banner WHERE id=? FOR UPDATE",id).isEmpty()) notFound();
        var args=new MapSqlParameterSource(bannerArgs(in)).addValue("id",id);
        named.update("UPDATE banner SET title=:title,image_url=:image,link_type=:type,product_id=:product,sort=:sort,status=:status WHERE id=:id",args);
    }
    public void deleteBanner(long id) { if(db.update("DELETE FROM banner WHERE id=?",id)!=1) notFound(); }
    private Map<String,Object> bannerArgs(BannerInput in) {
        Map<String,Object> args=new HashMap<>();args.put("title",in.title().trim());args.put("image",in.imageUrl());args.put("type",in.linkType());
        args.put("product",in.productId());args.put("sort",in.sort());args.put("status",in.status());return args;
    }
    private long insert(String sql,Map<String,?> params) {
        GeneratedKeyHolder key=new GeneratedKeyHolder();named.update(sql,new MapSqlParameterSource(params),key,new String[]{"id"});
        return Objects.requireNonNull(key.getKey()).longValue();
    }
    private static <T> T one(List<T> values) { if(values.isEmpty()) notFound();return values.get(0); }
    private static void notFound() { throw new BusinessException(HttpStatus.NOT_FOUND,40400,"请求的资源不存在或已下架"); }
}
