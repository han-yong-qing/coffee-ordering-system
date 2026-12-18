package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.dto.CommerceDto.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.coffee.ordering.dto.CommerceDto.*;

@Service
public class CommerceService {
    private record ProductRow(long id,String name,String image,BigDecimal price,int stock,boolean active) { }
    private record SpecOption(long id,String groupCode,String groupName,String optionName,BigDecimal delta,
                              boolean required,boolean defaultOption) { }
    private record CartRaw(long id,long productId,String specKey,List<Long> specIds,int quantity,
                           String name,String image,BigDecimal basePrice,int stock,boolean active) { }
    private record QuoteLine(long cartId,long productId,String name,String image,String specLabel,
                             BigDecimal unitPrice,int quantity,BigDecimal lineAmount,List<SpecOption> options) { }
    private record QuoteData(QuoteView view,String addressJson,List<QuoteLine> lines,String requestHash) { }
    private record RequestExisting(long id,String requestHash) { }
    private final JdbcTemplate db;
    private final NamedParameterJdbcTemplate named;
    private final ObjectMapper json;
    private final AddressService addresses;
    private final BigDecimal deliveryFee;
    private final SecureRandom random=new SecureRandom();
    private static final DateTimeFormatter ORDER_TIME=DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    public CommerceService(JdbcTemplate db,ObjectMapper json,AddressService addresses,
                           @Value("${app.delivery-fee:3.00}") BigDecimal deliveryFee) {
        this.db=db;this.named=new NamedParameterJdbcTemplate(db);this.json=json;this.addresses=addresses;
        this.deliveryFee=deliveryFee.setScale(2,RoundingMode.UNNECESSARY);
    }

    @Transactional public CartView cart(long userId) {
        List<CartRaw> rows=cartRows(userId,null,false);
        List<CartLine> result=new ArrayList<>();BigDecimal total=money(BigDecimal.ZERO);int quantity=0;
        for(CartRaw row:rows) {
            boolean active=row.active() && row.stock()>0;String reason=active?null:(row.stock()<=0?"商品库存不足":"商品已下架或分类已停用");
            BigDecimal unit=row.basePrice();String labels="";
            try {
                List<SpecOption> options=loadOptions(row.productId(),row.specIds(),false);
                if(!validateOptions(row.productId(),row.specIds(),false)) { active=false;reason="商品规格已调整，请重新选择"; }
                unit=unit.add(options.stream().map(SpecOption::delta).reduce(BigDecimal.ZERO,BigDecimal::add)).setScale(2);
                labels=labels(options);
            } catch(BusinessException ex) { active=false;reason="商品规格已调整，请重新选择"; }
            BigDecimal subtotal=money(unit.multiply(BigDecimal.valueOf(row.quantity())));
            result.add(new CartLine(row.id(),row.productId(),row.name(),row.image(),labels,unit,row.quantity(),subtotal,row.stock(),active,reason));
            if(active) { total=total.add(subtotal);quantity+=row.quantity(); }
        }
        return new CartView(result,money(total),quantity);
    }

    @Transactional public CartView add(long userId,CartAdd body) {
        ProductRow product=product(body.productId(),true);
        if(!product.active()) conflict("该商品当前不可购买");
        if(product.stock()<1) conflict("该商品库存不足");
        List<Long> ids=normalizeIds(body.specOptionIds());
        if(!validateOptions(product.id(),ids,true)) bad("商品规格不完整或已失效");
        String key=sha256(idsJson(ids));
        String optionJson=idsJson(ids);
        List<Integer> existing=db.query("SELECT quantity FROM cart_item WHERE user_id=? AND product_id=? AND spec_key=? FOR UPDATE",
                (rs,n)->rs.getInt(1),userId,product.id(),key);
        if(!existing.isEmpty() && existing.get(0)+body.quantity()>99) bad("单种规格在购物车中的数量不能超过 99");
        db.update("INSERT INTO cart_item(user_id,product_id,spec_key,spec_option_ids,quantity) VALUES(?,?,?,?,?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity),updated_at=CURRENT_TIMESTAMP(3)",
                userId,product.id(),key,optionJson,body.quantity());
        return cart(userId);
    }

    @Transactional public CartView quantity(long userId,long itemId,int value) {
        if(db.update("UPDATE cart_item SET quantity=?,updated_at=CURRENT_TIMESTAMP(3) WHERE id=? AND user_id=?",value,itemId,userId)!=1) notFound("购物车商品不存在");
        return cart(userId);
    }
    @Transactional public CartView remove(long userId,long itemId) {
        if(db.update("DELETE FROM cart_item WHERE id=? AND user_id=?",itemId,userId)!=1) notFound("购物车商品不存在");
        return cart(userId);
    }
    @Transactional public void clear(long userId) { db.update("DELETE FROM cart_item WHERE user_id=?",userId); }

    @Transactional(readOnly=true) public QuoteView preview(long userId,PreviewRequest request) {
        return quote(userId,request.addressId(),request.cartItemIds(),request.remark(),false).view();
    }

    @Transactional public OrderView createOrder(long userId,SubmitRequest request) {
        List<Long> cartIds=normalizeIds(request.cartItemIds());
        if(cartIds.size()!=request.cartItemIds().size()) bad("购物车商品不能重复选择");
        String requestHash=sha256(jsonString(Map.of("addressId",request.addressId(),"cartItemIds",cartIds,
                "quoteId",request.quoteId(),"remark",clean(request.remark()))));
        List<RequestExisting> existing=db.query("SELECT id,request_hash FROM order_info WHERE user_id=? AND request_id=? FOR UPDATE",
                (rs,n)->new RequestExisting(rs.getLong("id"),rs.getString("request_hash")),userId,request.requestId().trim());
        if(!existing.isEmpty()) {
            RequestExisting row=existing.get(0);
            if(!requestHash.equals(row.requestHash())) conflict("该请求编号已用于其他订单，请重新提交");
            return order(row.id(),userId,false);
        }
        QuoteData quote=quote(userId,request.addressId(),cartIds,request.remark(),true);
        if(!MessageDigest.isEqual(quote.view().quoteId().getBytes(StandardCharsets.US_ASCII),request.quoteId().getBytes(StandardCharsets.US_ASCII)))
            throw new BusinessException(HttpStatus.CONFLICT,40902,"商品、价格或地址信息已变化，请重新确认订单");

        Map<Long,Integer> quantities=new TreeMap<>();
        quote.lines().forEach(line->quantities.merge(line.productId(),line.quantity(),Integer::sum));
        for(var entry:quantities.entrySet()) {
            if(db.update("UPDATE product SET stock=stock-? WHERE id=? AND deleted=0 AND status=1 AND stock>=?",
                    entry.getValue(),entry.getKey(),entry.getValue())!=1) conflict("商品库存不足，请调整购物车后重试");
        }

        String orderNo="QH"+LocalDateTime.now(ZoneId.of("Asia/Shanghai")).format(ORDER_TIME)+String.format(Locale.ROOT,"%06d",random.nextInt(1_000_000));
        QuoteView view=quote.view();
        db.update("INSERT INTO order_info(order_no,user_id,request_id,request_hash,goods_amount,delivery_fee,total_amount,status,address_snapshot,remark) VALUES(?,?,?,?,?,?,?,'PENDING',?,?)",
                orderNo,userId,request.requestId().trim(),requestHash,view.goodsAmount(),view.deliveryFee(),view.totalAmount(),quote.addressJson(),clean(request.remark()));
        long orderId=Objects.requireNonNull(db.queryForObject("SELECT LAST_INSERT_ID()",Long.class));
        for(QuoteLine line:quote.lines()) {
            db.update("INSERT INTO order_item(order_id,product_id,product_name,product_image,unit_price,quantity,line_amount,spec_snapshot) VALUES(?,?,?,?,?,?,?,?)",
                    orderId,line.productId(),line.name(),line.image(),line.unitPrice(),line.quantity(),line.lineAmount(),snapshot(line.options()));
        }
        insertStatus(orderId,null,"PENDING",userId,"USER","演示结算下单");
        for(Long cartId:cartIds) if(db.update("DELETE FROM cart_item WHERE id=? AND user_id=?",cartId,userId)!=1) conflict("购物车已变化，请刷新后重试");
        return order(orderId,userId,false);
    }

    public PageView<OrderView> userOrders(long userId,int page,int size,String status) {
        return orders("o.user_id=?",new Object[]{userId},userId,false,page,size,status);
    }
    public PageView<OrderView> adminOrders(int page,int size,String status,String keyword) {
        StringBuilder where=new StringBuilder("1=1");List<Object> params=new ArrayList<>();
        if(keyword!=null&&!keyword.isBlank()) { where.append(" AND (o.order_no LIKE ? ESCAPE '!' OR u.nickname LIKE ? ESCAPE '!')");String value="%"+escapeLike(keyword.trim())+"%";params.add(value);params.add(value); }
        return orders(where.toString(),params.toArray(),0,true,page,size,status);
    }
    public OrderView userOrder(long userId,long orderId) { return order(orderId,userId,false); }
    public OrderView adminOrder(long orderId) { return order(orderId,0,true); }

    @Transactional public OrderView setAdminStatus(long adminId,long orderId,String target,String note) {
        Map<String,Object> row=orderRow(orderId,true);
        String current=(String)row.get("status");
        boolean valid=("PENDING".equals(current)&&"PREPARING".equals(target))
                ||("PREPARING".equals(current)&&"DELIVERING".equals(target))
                ||("DELIVERING".equals(current)&&"DELIVERED".equals(target));
        if(!valid) conflict("订单状态已变化或不允许此状态流转");
        String timeColumn="DELIVERED".equals(target)?",delivered_at=CURRENT_TIMESTAMP(3)":"";
        if(db.update("UPDATE order_info SET status=?,version=version+1"+timeColumn+" WHERE id=? AND status=?",target,orderId,current)!=1) conflict("订单状态已变化，请刷新后重试");
        insertStatus(orderId,current,target,adminId,"ADMIN",clean(note));
        return order(orderId,0,true);
    }

    @Transactional public OrderView cancel(long userId,long orderId,String reason) {
        Map<String,Object> row=orderRow(orderId,true);
        if(!Objects.equals(((Number)row.get("user_id")).longValue(),userId)) notFound("订单不存在");
        return cancelLocked(userId,orderId,row,reason,"USER");
    }
    @Transactional public OrderView adminCancel(long adminId,long orderId,String reason) {
        Map<String,Object> row=orderRow(orderId,true);
        return cancelLocked(adminId,orderId,row,reason,"ADMIN");
    }
    private OrderView cancelLocked(long operator,long orderId,Map<String,Object> row,String reason,String role) {
        String current=(String)row.get("status");
        if(!"PENDING".equals(current)) conflict("订单已开始制作，无法取消");
        if(db.update("UPDATE order_info SET status='CANCELLED',cancel_reason=?,cancelled_at=CURRENT_TIMESTAMP(3),version=version+1 WHERE id=? AND status='PENDING'",clean(reason),orderId)!=1) conflict("订单状态已变化，请刷新后重试");
        List<Map<String,Object>> items=db.queryForList("SELECT product_id,SUM(quantity) quantity FROM order_item WHERE order_id=? GROUP BY product_id ORDER BY product_id",orderId);
        for(Map<String,Object> item:items) db.update("UPDATE product SET stock=stock+? WHERE id=?",((Number)item.get("quantity")).intValue(),((Number)item.get("product_id")).longValue());
        insertStatus(orderId,current,"CANCELLED",operator,role,clean(reason));
        return order(orderId,"USER".equals(role)?operator:0,!"USER".equals(role));
    }
    @Transactional public OrderView confirm(long userId,long orderId) {
        Map<String,Object> row=orderRow(orderId,true);
        if(!Objects.equals(((Number)row.get("user_id")).longValue(),userId)) notFound("订单不存在");
        if(!"DELIVERED".equals(row.get("status"))) conflict("只有已送达的订单可以确认收货");
        if(db.update("UPDATE order_info SET status='COMPLETED',completed_at=CURRENT_TIMESTAMP(3),version=version+1 WHERE id=? AND user_id=? AND status='DELIVERED'",orderId,userId)!=1) conflict("订单状态已变化，请刷新后重试");
        List<Map<String,Object>> items=db.queryForList("SELECT product_id,SUM(quantity) quantity FROM order_item WHERE order_id=? GROUP BY product_id",orderId);
        for(Map<String,Object> item:items) db.update("UPDATE product SET sales=sales+? WHERE id=?",((Number)item.get("quantity")).intValue(),((Number)item.get("product_id")).longValue());
        insertStatus(orderId,"DELIVERED","COMPLETED",userId,"USER","用户确认收货");
        return order(orderId,userId,false);
    }

    private QuoteData quote(long userId,long addressId,List<Long> rawIds,String remark,boolean lock) {
        List<Long> ids=normalizeIds(rawIds);
        if(ids.isEmpty()||ids.size()!=rawIds.size()||ids.size()>50) bad("请选择有效的购物车商品");
        AddressView address=addresses.requireOwned(userId,addressId,lock);
        List<CartRaw> cart=cartRows(userId,ids,lock);
        if(cart.size()!=ids.size()) notFound("部分购物车商品已变化，请刷新");
        List<QuoteLine> lines=new ArrayList<>();BigDecimal goods=BigDecimal.ZERO;
        for(CartRaw item:cart) {
            if(!item.active()) conflict("商品已下架或所属分类已停用");
            if(item.stock()<item.quantity()) conflict("商品库存不足，请调整购物车后重试");
            if(!validateOptions(item.productId(),item.specIds(),lock)) conflict("商品规格已变化，请重新选择");
            List<SpecOption> options=loadOptions(item.productId(),item.specIds(),lock);
            BigDecimal price=item.basePrice().add(options.stream().map(SpecOption::delta).reduce(BigDecimal.ZERO,BigDecimal::add)).setScale(2,RoundingMode.UNNECESSARY);
            BigDecimal amount=money(price.multiply(BigDecimal.valueOf(item.quantity())));
            lines.add(new QuoteLine(item.id(),item.productId(),item.name(),item.image(),labels(options),price,item.quantity(),amount,options));
            goods=goods.add(amount);
        }
        goods=money(goods);BigDecimal total=money(goods.add(deliveryFee));
        QuoteAddress addressView=addressView(address);
        String addressJson=jsonString(Map.of("contactName",address.contactName(),"phone",address.phone(),"province",address.province(),
                "city",address.city(),"district",address.district(),"detailAddress",address.detailAddress(),"fullAddress",addressView.fullAddress()));
        List<Map<String,Object>> canonical=lines.stream().map(l->Map.<String,Object>of("cartId",l.cartId(),"productId",l.productId(),"name",l.name(),
                "image",l.image(),"unitPrice",l.unitPrice().toPlainString(),"quantity",l.quantity(),"spec",snapshotMap(l.options()))).toList();
        String quoteId=sha256(jsonString(Map.of("address",addressJson,"items",canonical,"deliveryFee",deliveryFee.toPlainString(),"remark",clean(remark))));
        QuoteView view=new QuoteView(quoteId,addressView,lines.stream().map(this::lineView).toList(),goods,deliveryFee,total);
        return new QuoteData(view,addressJson,lines,quoteId);
    }

    private List<CartRaw> cartRows(long userId,List<Long> ids,boolean lock) {
        String sql="SELECT ci.id,ci.product_id,ci.spec_key,ci.spec_option_ids,ci.quantity,p.name,p.image_url,p.price,p.stock,(p.status=1 AND p.deleted=0 AND c.status=1 AND c.deleted=0) active FROM cart_item ci JOIN product p ON p.id=ci.product_id JOIN product_category c ON c.id=p.category_id WHERE ci.user_id=?";
        List<Object> args=new ArrayList<>();args.add(userId);
        if(ids!=null) { if(ids.isEmpty()) return List.of();sql+=" AND ci.id IN ("+String.join(",",Collections.nCopies(ids.size(),"?"))+")";args.addAll(ids); }
        sql+=" ORDER BY ci.product_id,ci.id"+(lock?" FOR UPDATE":"");
        return db.query(sql,(rs,n)->new CartRaw(rs.getLong("id"),rs.getLong("product_id"),rs.getString("spec_key"),parseIds(rs.getString("spec_option_ids")),
                rs.getInt("quantity"),rs.getString("name"),rs.getString("image_url"),rs.getBigDecimal("price"),rs.getInt("stock"),rs.getBoolean("active")),args.toArray());
    }
    private ProductRow product(long id,boolean lock) {
        List<ProductRow> found=db.query("SELECT p.id,p.name,p.image_url,p.price,p.stock,(p.status=1 AND p.deleted=0 AND c.status=1 AND c.deleted=0) active FROM product p JOIN product_category c ON c.id=p.category_id WHERE p.id=?"+(lock?" FOR UPDATE":""),
                (rs,n)->new ProductRow(rs.getLong("id"),rs.getString("name"),rs.getString("image_url"),rs.getBigDecimal("price"),rs.getInt("stock"),rs.getBoolean("active")),id);
        if(found.isEmpty()) notFound("商品不存在");return found.get(0);
    }
    private boolean validateOptions(long productId,List<Long> ids,boolean lock) {
        List<SpecOption> all=db.query("SELECT id,group_code,group_name,option_name,price_delta,is_required,is_default FROM product_spec WHERE product_id=? AND status=1 ORDER BY group_code,id"+(lock?" FOR UPDATE":""),
                (rs,n)->new SpecOption(rs.getLong("id"),rs.getString("group_code"),rs.getString("group_name"),rs.getString("option_name"),rs.getBigDecimal("price_delta"),rs.getBoolean("is_required"),rs.getBoolean("is_default")),productId);
        Map<Long,SpecOption> chosen=new HashMap<>();for(SpecOption option:all) chosen.put(option.id(),option);
        Set<String> groups=new HashSet<>();
        for(Long id:ids) { SpecOption option=chosen.get(id);if(option==null||!groups.add(option.groupCode())) return false; }
        Map<String,SpecOption> required=new HashMap<>();for(SpecOption option:all) if(option.required()) required.putIfAbsent(option.groupCode(),option);
        return required.keySet().stream().allMatch(groups::contains);
    }
    private List<SpecOption> loadOptions(long productId,List<Long> ids,boolean lock) {
        if(ids.isEmpty()) return List.of();
        MapSqlParameterSource params=new MapSqlParameterSource().addValue("product",productId).addValue("ids",ids);
        return named.query("SELECT id,group_code,group_name,option_name,price_delta,is_required,is_default FROM product_spec WHERE product_id=:product AND status=1 AND id IN (:ids) ORDER BY group_code,id"+(lock?" FOR UPDATE":""),params,
                (rs,n)->new SpecOption(rs.getLong("id"),rs.getString("group_code"),rs.getString("group_name"),rs.getString("option_name"),rs.getBigDecimal("price_delta"),rs.getBoolean("is_required"),rs.getBoolean("is_default")));
    }
    private PageView<OrderView> orders(String base,Object[] baseParams,long userId,boolean admin,int page,int size,String status) {
        String where=base;
        List<Object> params=new ArrayList<>(Arrays.asList(baseParams));
        if(status!=null&&!status.isBlank()) { where+=" AND o.status=?";params.add(status); }
        long total=Objects.requireNonNull(db.queryForObject("SELECT COUNT(*) FROM order_info o JOIN sys_user u ON u.id=o.user_id WHERE "+where,Long.class,params.toArray()));
        params.add(size);params.add((page-1)*size);
        List<Long> ids=db.query("SELECT o.id FROM order_info o JOIN sys_user u ON u.id=o.user_id WHERE "+where+" ORDER BY o.created_at DESC,o.id DESC LIMIT ? OFFSET ?",
                (rs,n)->rs.getLong(1),params.toArray());
        return new PageView<>(ids.stream().map(id->order(id,userId,admin,false)).toList(),total,page,size);
    }
    private OrderView order(long id,long userId,boolean admin) {
        return order(id,userId,admin,true);
    }
    private OrderView order(long id,long userId,boolean admin,boolean detail) {
        List<Map<String,Object>> found=db.queryForList("SELECT o.*,u.nickname FROM order_info o JOIN sys_user u ON u.id=o.user_id WHERE o.id=?"+(admin?"":" AND o.user_id=?"),admin?new Object[]{id}:new Object[]{id,userId});
        if(found.isEmpty()) notFound("订单不存在");Map<String,Object> row=found.get(0);
        List<OrderLine> items=db.query("SELECT product_id,product_name,product_image,unit_price,quantity,line_amount,spec_snapshot FROM order_item WHERE order_id=? ORDER BY id",
                (rs,n)->new OrderLine(rs.getLong("product_id"),rs.getString("product_name"),rs.getString("product_image"),specLabels(parseSpecSnapshot(rs.getString("spec_snapshot"))),
                        rs.getBigDecimal("unit_price"),rs.getInt("quantity"),rs.getBigDecimal("line_amount")),id);
        List<StatusEvent> history=db.query("SELECT before_status,after_status,operator_role,note,created_at FROM order_status_log WHERE order_id=? ORDER BY id",
                (rs,n)->new StatusEvent(rs.getString("before_status"),rs.getString("after_status"),rs.getString("operator_role"),rs.getString("note"),time(rs.getTimestamp("created_at"))),id);
        QuoteAddress address=parseAddress((String)row.get("address_snapshot"));
        if(!detail) address=new QuoteAddress(address.contactName(),maskPhone(address.phone()),null);
        Long orderId=((Number)row.get("id")).longValue();
        boolean reviewed=db.queryForObject("SELECT COUNT(*) FROM product_comment WHERE order_id=?",Integer.class,orderId)>0;
        return new OrderView(orderId,(String)row.get("order_no"),((Number)row.get("user_id")).longValue(),(String)row.get("status"),statusLabel((String)row.get("status")),address,
                (String)row.get("remark"),(String)row.get("cancel_reason"),(BigDecimal)row.get("goods_amount"),(BigDecimal)row.get("delivery_fee"),(BigDecimal)row.get("total_amount"),items,history,reviewed,
                ((Number)row.get("version")).longValue(),time(row.get("created_at")),time(row.get("delivered_at")),time(row.get("completed_at")));
    }
    private Map<String,Object> orderRow(long id,boolean lock) {
        List<Map<String,Object>> rows=db.queryForList("SELECT id,user_id,status,version FROM order_info WHERE id=?"+(lock?" FOR UPDATE":""),id);
        if(rows.isEmpty()) notFound("订单不存在");return rows.get(0);
    }
    private void insertStatus(long id,String from,String to,long operator,String role,String note) {
        db.update("INSERT INTO order_status_log(order_id,before_status,after_status,operator_id,operator_role,note) VALUES(?,?,?,?,?,?)",id,from,to,operator,role,note);
    }
    private OrderLine lineView(QuoteLine l) { return new OrderLine(l.productId(),l.name(),l.image(),l.specLabel(),l.unitPrice(),l.quantity(),l.lineAmount()); }
    private QuoteAddress addressView(AddressView a) {
        return new QuoteAddress(a.contactName(),a.phone(),String.join(" ",List.of(clean(a.province()),clean(a.city()),clean(a.district()),clean(a.detailAddress())).stream().filter(s->!s.isBlank()).toList()));
    }
    private String labels(List<SpecOption> values) { return values.stream().map(v->v.groupName()+"："+v.optionName()+(v.delta().signum()>0?" +¥"+money(v.delta()).toPlainString():"")).reduce((a,b)->a+" / "+b).orElse("标准规格"); }
    private String specLabels(List<SpecOption> values) { return labels(values); }
    private List<Map<String,Object>> snapshotMap(List<SpecOption> values) {
        return values.stream().map(v->{Map<String,Object> m=new LinkedHashMap<>();m.put("id",v.id());m.put("groupCode",v.groupCode());m.put("groupName",v.groupName());m.put("optionName",v.optionName());m.put("priceDelta",money(v.delta()).toPlainString());return m;}).toList();
    }
    private String snapshot(List<SpecOption> options) { return jsonString(snapshotMap(options)); }
    private List<SpecOption> parseSpecSnapshot(String text) {
        try { List<Map<String,Object>> values=json.readValue(text,new TypeReference<>(){});return values.stream().map(v->new SpecOption(((Number)v.get("id")).longValue(),(String)v.get("groupCode"),(String)v.get("groupName"),(String)v.get("optionName"),new BigDecimal(v.get("priceDelta").toString()),false,false)).toList(); }
        catch(Exception ex) { return List.of(); }
    }
    private QuoteAddress parseAddress(String text) {
        try { Map<String,Object> a=json.readValue(text,new TypeReference<>(){});return new QuoteAddress((String)a.get("contactName"),(String)a.get("phone"),(String)a.get("fullAddress")); }
        catch(Exception ex) { throw new IllegalStateException("Stored order address snapshot is invalid"); }
    }
    private List<Long> parseIds(String text) {
        try { return json.readValue(text,new TypeReference<List<Long>>(){}); }
        catch(Exception ex) { throw new BusinessException(HttpStatus.CONFLICT,40903,"购物车规格数据异常，请删除后重新选择"); }
    }
    private String idsJson(List<Long> ids) { return jsonString(ids); }
    private String jsonString(Object value) {
        try { return json.writeValueAsString(value); }
        catch(Exception ex) { throw new IllegalStateException("Could not serialize business snapshot",ex); }
    }
    private static List<Long> normalizeIds(List<Long> values) { return values.stream().distinct().sorted().toList(); }
    private static BigDecimal money(BigDecimal value) { return value.setScale(2,RoundingMode.HALF_UP); }
    private static String sha256(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(Exception ex) { throw new IllegalStateException(ex); }
    }
    private static String clean(String value) { return value==null?"":value.trim(); }
    private static String escapeLike(String value) { return value.replace("!","!!").replace("%","!%").replace("_","!_"); }
    private static String time(Object value) { return value==null?null:value instanceof java.sql.Timestamp t?t.toLocalDateTime().atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime().toString():value instanceof LocalDateTime t?t.atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime().toString():value.toString(); }
    private static String maskPhone(String phone) { return phone!=null&&phone.length()==11?phone.substring(0,3)+"****"+phone.substring(7):"****"; }
    private static String statusLabel(String status) {
        return switch(status) { case "PENDING"->"待制作";case "PREPARING"->"制作中";case "DELIVERING"->"配送中";case "DELIVERED"->"已送达";case "COMPLETED"->"已完成";case "CANCELLED"->"已取消";default->"未知状态"; };
    }
    private static void bad(String message) { throw new BusinessException(HttpStatus.BAD_REQUEST,40000,message); }
    private static void conflict(String message) { throw new BusinessException(HttpStatus.CONFLICT,40900,message); }
    private static void notFound(String message) { throw new BusinessException(HttpStatus.NOT_FOUND,40400,message); }
}
