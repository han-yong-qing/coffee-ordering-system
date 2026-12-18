package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.dto.CommerceDto.AddressInput;
import com.coffee.ordering.dto.CommerceDto.AddressView;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class AddressService {
    private static final RowMapper<AddressView> ROW=(r,n)->new AddressView(r.getLong("id"),r.getString("contact_name"),
            r.getString("phone"),r.getString("province"),r.getString("city"),r.getString("district"),
            r.getString("detail_address"),r.getBoolean("is_default"));
    private final JdbcTemplate db;
    public AddressService(JdbcTemplate db) { this.db=db; }
    public List<AddressView> list(long userId) {
        return db.query("SELECT id,contact_name,phone,province,city,district,detail_address,is_default FROM user_address WHERE user_id=? AND deleted=0 ORDER BY is_default DESC,id DESC",ROW,userId);
    }
    @Transactional public AddressView create(long userId,AddressInput body) {
        lockUser(userId);
        int defaultCount=db.queryForObject("SELECT COUNT(*) FROM user_address WHERE user_id=? AND deleted=0 AND is_default=1",Integer.class,userId);
        boolean makeDefault=body.isDefault() || defaultCount==0;
        if(makeDefault) db.update("UPDATE user_address SET is_default=0 WHERE user_id=? AND deleted=0",userId);
        db.update("INSERT INTO user_address(user_id,contact_name,phone,province,city,district,detail_address,is_default) VALUES(?,?,?,?,?,?,?,?)",
                userId,body.contactName().trim(),body.phone(),clean(body.province()),clean(body.city()),clean(body.district()),body.detailAddress().trim(),makeDefault?1:0);
        Long id=db.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
        return one(db.query("SELECT id,contact_name,phone,province,city,district,detail_address,is_default FROM user_address WHERE id=? AND user_id=?",ROW,id,userId));
    }
    @Transactional public AddressView update(long userId,long id,AddressInput body) {
        lockUser(userId); requireOwned(userId,id,true);
        int count=db.queryForObject("SELECT COUNT(*) FROM user_address WHERE user_id=? AND deleted=0 AND is_default=1",Integer.class,userId);
        boolean makeDefault=body.isDefault() || count==0;
        if(makeDefault) db.update("UPDATE user_address SET is_default=0 WHERE user_id=? AND deleted=0",userId);
        db.update("UPDATE user_address SET contact_name=?,phone=?,province=?,city=?,district=?,detail_address=?,is_default=? WHERE id=? AND user_id=? AND deleted=0",
                body.contactName().trim(),body.phone(),clean(body.province()),clean(body.city()),clean(body.district()),body.detailAddress().trim(),makeDefault?1:0,id,userId);
        return requireOwned(userId,id,false);
    }
    @Transactional public void setDefault(long userId,long id) {
        lockUser(userId); requireOwned(userId,id,true);
        db.update("UPDATE user_address SET is_default=0 WHERE user_id=? AND deleted=0",userId);
        if(db.update("UPDATE user_address SET is_default=1 WHERE id=? AND user_id=? AND deleted=0",id,userId)!=1) notFound();
    }
    @Transactional public void delete(long userId,long id) {
        lockUser(userId); AddressView address=requireOwned(userId,id,true);
        db.update("UPDATE user_address SET deleted=1,is_default=0 WHERE id=? AND user_id=? AND deleted=0",id,userId);
        if(address.isDefault()) {
            Long next=db.query("SELECT id FROM user_address WHERE user_id=? AND deleted=0 ORDER BY id DESC LIMIT 1 FOR UPDATE",rs->rs.next()?rs.getLong(1):null,userId);
            if(next!=null) db.update("UPDATE user_address SET is_default=1 WHERE id=? AND user_id=? AND deleted=0",next,userId);
        }
    }
    public AddressView requireOwned(long userId,long id,boolean lock) {
        List<AddressView> list=db.query("SELECT id,contact_name,phone,province,city,district,detail_address,is_default FROM user_address WHERE id=? AND user_id=? AND deleted=0"+(lock?" FOR UPDATE":""),ROW,id,userId);
        return one(list);
    }
    private void lockUser(long id) {
        if(db.queryForList("SELECT id FROM sys_user WHERE id=? AND status=1 FOR UPDATE",id).isEmpty()) notFound();
    }
    private static String clean(String value) { return value==null?"":value.trim(); }
    private static AddressView one(List<AddressView> values) {
        if(values.isEmpty()) notFound();return values.get(0);
    }
    private static void notFound() { throw new BusinessException(HttpStatus.NOT_FOUND,40400,"收货地址不存在或不可用"); }
}
