package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.dto.CatalogDto.*;
import com.coffee.ordering.repository.CatalogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;

@Service
public class CatalogService {
    private final CatalogRepository repository;
    public CatalogService(CatalogRepository repository) { this.repository=repository; }
    @Transactional public long createCategory(CategoryInput body) { return repository.createCategory(body); }
    @Transactional public void updateCategory(long id,CategoryInput body) { repository.category(id,true);repository.updateCategory(id,body); }
    @Transactional public void deleteCategory(long id) { repository.category(id,true);repository.deleteCategory(id); }
    @Transactional public long createProduct(ProductInput body) {
        repository.category(body.categoryId(),true);validate(body);
        long id=repository.createProduct(body);repository.saveSpecs(id,body.specs());return id;
    }
    @Transactional public void updateProduct(long id,ProductInput body) {
        repository.category(body.categoryId(),true);repository.lockProduct(id);validate(body);
        repository.updateProduct(id,body);repository.saveSpecs(id,body.specs());
    }
    @Transactional public void deleteProduct(long id) { repository.lockProduct(id);repository.deleteProduct(id); }
    @Transactional public long createBanner(BannerInput body) { validateBanner(body);return repository.createBanner(body); }
    @Transactional public void updateBanner(long id,BannerInput body) { validateBanner(body);repository.updateBanner(id,body); }
    @Transactional public void deleteBanner(long id) { repository.deleteBanner(id); }
    public void validate(ProductInput body) {
        validImage(body.imageUrl());
        Map<String,List<SpecInput>> groups=new HashMap<>();
        for(SpecInput spec:body.specs()) groups.computeIfAbsent(spec.groupCode(),key->new ArrayList<>()).add(spec);
        for(List<SpecInput> group:groups.values()) {
            SpecInput first=group.get(0);
            Set<String> names=new HashSet<>();int defaults=0;int enabled=0;
            for(SpecInput spec:group) {
                if(!first.groupName().trim().equals(spec.groupName().trim()) || first.required()!=spec.required()) bad("同一规格组的名称与必选设置必须一致");
                if(!names.add(spec.optionName().trim().toLowerCase(Locale.ROOT))) bad("同一规格组不能有重复选项");
                if(spec.defaultOption() && spec.status()==0) bad("停用选项不能设为默认");
                if(spec.status()==1) { enabled++;if(spec.defaultOption()) defaults++; }
            }
            if(defaults>1 || first.required() && (enabled==0 || defaults!=1)) bad("必选规格组需要一个启用的默认选项；每组最多一个默认选项");
        }
    }
    private void validateBanner(BannerInput body) {
        validImage(body.imageUrl());
        if("NONE".equals(body.linkType()) && body.productId()!=null || "PRODUCT".equals(body.linkType()) && body.productId()==null) bad("轮播图关联商品设置不正确");
        if(body.productId()!=null) {
            repository.lockProduct(body.productId());
            repository.product(body.productId(),body.status()==0);
        }
    }
    public static void validImage(String url) {
        if(url==null || !(url.equals("/assets/coffee-placeholder.svg") || url.matches("/media/[a-f0-9]{32}\\.(png|jpg)"))) bad("请选择已上传的图片");
    }
    private static void bad(String message) { throw new BusinessException(HttpStatus.BAD_REQUEST,40003,message); }
}
