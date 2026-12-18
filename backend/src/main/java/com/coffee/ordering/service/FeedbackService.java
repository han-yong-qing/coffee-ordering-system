package com.coffee.ordering.service;

import com.coffee.ordering.common.BusinessException;
import com.coffee.ordering.dto.FeedbackDto.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.sql.Timestamp;

@Service
public class FeedbackService {
    private final JdbcTemplate db;
    public FeedbackService(JdbcTemplate db) { this.db=db; }

    @Transactional public Map<String,Object> comment(long userId,long orderId,CommentInput input) {
        List<String> status=db.query("SELECT status FROM order_info WHERE id=? AND user_id=? FOR UPDATE",(rs,n)->rs.getString(1),orderId,userId);
        if(status.isEmpty()) throw new BusinessException(HttpStatus.NOT_FOUND,40400,"订单不存在");
        if(!"COMPLETED".equals(status.get(0))) throw new BusinessException(HttpStatus.CONFLICT,40900,"只有已完成订单可以评价");
        try { db.update("INSERT INTO product_comment(order_id,user_id,score,content) VALUES(?,?,?,?)",orderId,userId,input.score(),input.content().trim()); }
        catch(org.springframework.dao.DuplicateKeyException ex) { throw new BusinessException(HttpStatus.CONFLICT,40900,"该订单已经评价"); }
        return ownComment(userId,orderId);
    }
    public Map<String,Object> ownComment(long userId,long orderId) {
        List<Map<String,Object>> rows=db.queryForList("SELECT id,order_id orderId,score,content,created_at createdAt FROM product_comment WHERE order_id=? AND user_id=?",orderId,userId);
        if(rows.isEmpty()) throw new BusinessException(HttpStatus.NOT_FOUND,40400,"评价不存在");return wire(rows.get(0));
    }
    public void visibility(long id,boolean visible) {
        if(db.update("UPDATE product_comment SET status=? WHERE id=?",visible?1:0,id)!=1) throw new BusinessException(HttpStatus.NOT_FOUND,40400,"评价不存在");
    }
    public Page<Map<String,Object>> productComments(long productId,int page,int size) {
        String where=" FROM product_comment c WHERE c.status=1 AND EXISTS(SELECT 1 FROM order_item i WHERE i.order_id=c.order_id AND i.product_id=?)";
        long total=Objects.requireNonNull(db.queryForObject("SELECT COUNT(*)"+where,Long.class,productId));
        List<Map<String,Object>> records=db.queryForList("SELECT c.id,c.score,c.content,c.created_at createdAt"+where+" ORDER BY c.created_at DESC,c.id DESC LIMIT ? OFFSET ?",productId,size,(page-1)*size);
        return new Page<>(records.stream().map(FeedbackService::wire).toList(),total,page,size);
    }
    public Page<Map<String,Object>> comments(int page,int size) {
        long total=Objects.requireNonNull(db.queryForObject("SELECT COUNT(*) FROM product_comment c JOIN sys_user u ON u.id=c.user_id",Long.class));
        List<Map<String,Object>> records=db.queryForList("SELECT c.id,c.order_id orderId,o.order_no orderNo,c.score,c.content,c.status,c.created_at createdAt,u.nickname FROM product_comment c JOIN sys_user u ON u.id=c.user_id JOIN order_info o ON o.id=c.order_id ORDER BY c.created_at DESC,c.id DESC LIMIT ? OFFSET ?",size,(page-1)*size);
        return new Page<>(records.stream().map(FeedbackService::wire).toList(),total,page,size);
    }
    @Transactional public Map<String,Object> message(long userId,MessageInput input) {
        db.update("INSERT INTO user_message(user_id,content) VALUES(?,?)",userId,input.content().trim());
        return wire(db.queryForMap("SELECT id,content,reply_content replyContent,replied_at repliedAt,created_at createdAt FROM user_message WHERE id=LAST_INSERT_ID()"));
    }
    public Page<Map<String,Object>> myMessages(long userId,int page,int size) {
        long total=Objects.requireNonNull(db.queryForObject("SELECT COUNT(*) FROM user_message WHERE user_id=?",Long.class,userId));
        List<Map<String,Object>> records=db.queryForList("SELECT id,content,reply_content replyContent,replied_at repliedAt,created_at createdAt FROM user_message WHERE user_id=? ORDER BY created_at DESC,id DESC LIMIT ? OFFSET ?",userId,size,(page-1)*size);
        return new Page<>(records.stream().map(FeedbackService::wire).toList(),total,page,size);
    }
    public Page<Map<String,Object>> messages(int page,int size) {
        long total=Objects.requireNonNull(db.queryForObject("SELECT COUNT(*) FROM user_message",Long.class));
        List<Map<String,Object>> records=db.queryForList("SELECT m.id,m.user_id userId,u.nickname,m.content,m.reply_content replyContent,m.replied_at repliedAt,m.created_at createdAt FROM user_message m JOIN sys_user u ON u.id=m.user_id ORDER BY (m.reply_content IS NULL) DESC,m.created_at DESC,m.id DESC LIMIT ? OFFSET ?",size,(page-1)*size);
        return new Page<>(records.stream().map(FeedbackService::wire).toList(),total,page,size);
    }
    @Transactional public Map<String,Object> reply(long adminId,long id,ReplyInput input) {
        int changed=db.update("UPDATE user_message SET reply_content=?,replied_by=?,replied_at=CURRENT_TIMESTAMP(3) WHERE id=?",input.content().trim(),adminId,id);
        if(changed!=1) throw new BusinessException(HttpStatus.NOT_FOUND,40400,"留言不存在");
        return wire(db.queryForMap("SELECT id,user_id userId,content,reply_content replyContent,replied_at repliedAt,created_at createdAt FROM user_message WHERE id=?",id));
    }
    public Map<String,Object> stats(String from,String to) {
        String start=from+" 00:00:00", end=LocalDate.parse(to).plusDays(1)+" 00:00:00";
        Map<String,Object> totals=db.queryForMap("SELECT COUNT(*) orderCount,COALESCE(SUM(status<>'CANCELLED'),0) activeOrders,COALESCE(SUM(status='COMPLETED'),0) completedOrders,COALESCE(SUM(CASE WHEN status='COMPLETED' THEN total_amount ELSE 0 END),0) completedAmount,COALESCE(SUM(CASE WHEN status<>'CANCELLED' THEN total_amount ELSE 0 END),0) orderAmount FROM order_info WHERE created_at>=? AND created_at<?",start,end);
        totals.put("completedAmount",((BigDecimal)totals.get("completedAmount")).setScale(2));
        totals.put("orderAmount",((BigDecimal)totals.get("orderAmount")).setScale(2));
        List<Map<String,Object>> states=db.queryForList("SELECT status,COUNT(*) count FROM order_info WHERE created_at>=? AND created_at<? GROUP BY status ORDER BY status",start,end);
        List<Map<String,Object>> top=db.queryForList("SELECT i.product_id productId,MAX(i.product_name) productName,SUM(i.quantity) quantity FROM order_item i JOIN order_info o ON o.id=i.order_id WHERE o.status='COMPLETED' AND o.created_at>=? AND o.created_at<? GROUP BY i.product_id ORDER BY quantity DESC,i.product_id LIMIT 10",start,end);
        Map<String,Object> result=new LinkedHashMap<>();result.putAll(totals);result.put("statusDistribution",states);result.put("topProducts",top);result.put("from",from);result.put("to",to);result.put("currencyNote","演示结算金额，不代表真实收款");return result;
    }
    private static Map<String,Object> wire(Map<String,Object> row) {
        Map<String,Object> result=new LinkedHashMap<>();row.forEach((k,v)->result.put(k,v instanceof Timestamp t?t.toLocalDateTime().atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime().toString():v instanceof LocalDateTime t?t.atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime().toString():v));return result;
    }
}
