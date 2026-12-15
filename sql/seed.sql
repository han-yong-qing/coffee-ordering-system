-- 只向刚创建的空表插入演示数据；主键冲突时停止，不更新已有资料。
USE coffee_ordering;
SET NAMES utf8mb4;
SET time_zone = '+08:00';
START TRANSACTION;
INSERT INTO sys_user (id,openid,username,password_hash,nickname,role) VALUES
(1,NULL,'admin','$2a$10$lUxCMOij2pXFCj5uf7c7KuJdCv/RFO3KAVRKEEINJzhmDqiWxDAmi','演示管理员','ADMIN'),
(2,'dev_user_a',NULL,NULL,'演示用户甲','USER'),
(3,'dev_user_b',NULL,NULL,'演示用户乙','USER');

INSERT INTO product_category (id,name,sort) VALUES (1,'经典咖啡',10),(2,'风味特调',20),(3,'非咖饮品',30);
INSERT INTO product (id,category_id,name,price,stock,image_url,description,is_new,is_recommended,sort) VALUES
(1,1,'经典美式',18.00,100,'/assets/coffee-placeholder.svg','浓缩咖啡与水的纯粹组合，清爽干净。',0,1,10),
(2,1,'醇香拿铁',24.00,100,'/assets/coffee-placeholder.svg','浓缩咖啡融入牛奶，口感柔和。',0,1,20),
(3,1,'卡布奇诺',25.00,80,'/assets/coffee-placeholder.svg','绵密奶泡与咖啡香气相遇。',0,0,30),
(4,2,'燕麦拿铁',28.00,60,'/assets/coffee-placeholder.svg','燕麦饮与浓缩咖啡的风味搭配。',1,1,40),
(5,2,'生椰拿铁',28.00,60,'/assets/coffee-placeholder.svg','椰香与咖啡相融，风味轻盈。',1,1,50),
(6,2,'香草拿铁',27.00,70,'/assets/coffee-placeholder.svg','香草风味融入经典拿铁。',0,0,60),
(7,3,'热巧克力',22.00,80,'/assets/coffee-placeholder.svg','可可与牛奶的温暖组合。',0,0,70),
(8,3,'抹茶牛乳',24.00,80,'/assets/coffee-placeholder.svg','抹茶与牛奶的清香组合。',1,0,80);

INSERT INTO product_spec (product_id,group_code,group_name,option_name,price_delta,is_required,is_default,sort)
SELECT id,'TEMPERATURE','温度','热',0.00,1,1,10 FROM product;
INSERT INTO product_spec (product_id,group_code,group_name,option_name,price_delta,is_required,is_default,sort)
SELECT id,'TEMPERATURE','温度','冰',0.00,1,0,20 FROM product WHERE id<>7;
INSERT INTO product_spec (product_id,group_code,group_name,option_name,price_delta,is_required,is_default,sort)
SELECT id,'SWEETNESS','糖度','标准糖',0.00,1,1,30 FROM product WHERE id<>1;
INSERT INTO product_spec (product_id,group_code,group_name,option_name,price_delta,is_required,is_default,sort)
SELECT id,'SWEETNESS','糖度','少糖',0.00,1,0,40 FROM product WHERE id<>1;
INSERT INTO product_spec (product_id,group_code,group_name,option_name,price_delta,is_required,is_default,sort)
SELECT id,'SHOT','浓缩加量','额外一份浓缩',3.00,0,0,50 FROM product WHERE category_id IN (1,2);

INSERT INTO banner (id,title,image_url,link_type,product_id,sort) VALUES
(1,'一杯好咖啡，开启好心情','/assets/coffee-placeholder.svg','PRODUCT',2,10),
(2,'新品燕麦拿铁','/assets/coffee-placeholder.svg','PRODUCT',4,20);
COMMIT;
