-- 仅用于新建的空开发库。不要在已有业务库执行；没有 DROP 或自动重建。
CREATE DATABASE coffee_ordering CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE coffee_ordering;
SET NAMES utf8mb4;
SET time_zone = '+08:00';

CREATE TABLE sys_user (
  id BIGINT NOT NULL AUTO_INCREMENT,
  openid VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
  username VARCHAR(64) NULL,
  password_hash VARCHAR(100) CHARACTER SET ascii NULL,
  nickname VARCHAR(64) NOT NULL,
  avatar_url VARCHAR(500) NULL,
  role VARCHAR(16) NOT NULL DEFAULT 'USER',
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_openid (openid),
  UNIQUE KEY uk_user_username (username),
  CONSTRAINT ck_user_role CHECK (role IN ('USER','ADMIN')),
  CONSTRAINT ck_user_status CHECK (status IN (0,1)),
  CONSTRAINT ck_user_identity CHECK (
    (role='ADMIN' AND username IS NOT NULL AND password_hash IS NOT NULL)
    OR (role='USER' AND openid IS NOT NULL))
) ENGINE=InnoDB COMMENT='微信用户与管理员';

CREATE TABLE product_category (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(64) NOT NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_category_display (deleted,status,sort),
  CONSTRAINT ck_category_status CHECK (status IN (0,1) AND deleted IN (0,1))
) ENGINE=InnoDB COMMENT='商品分类';

CREATE TABLE product (
  id BIGINT NOT NULL AUTO_INCREMENT,
  category_id BIGINT NOT NULL,
  name VARCHAR(100) NOT NULL,
  price DECIMAL(10,2) NOT NULL,
  stock INT NOT NULL DEFAULT 0,
  image_url VARCHAR(500) NOT NULL,
  description VARCHAR(2000) NOT NULL DEFAULT '',
  status TINYINT NOT NULL DEFAULT 1,
  is_new TINYINT NOT NULL DEFAULT 0,
  is_recommended TINYINT NOT NULL DEFAULT 0,
  sales INT NOT NULL DEFAULT 0,
  sort INT NOT NULL DEFAULT 0,
  version INT NOT NULL DEFAULT 0,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_product_category (category_id,deleted,status,sort),
  KEY idx_product_display (deleted,status,is_recommended,is_new),
  CONSTRAINT fk_product_category FOREIGN KEY (category_id) REFERENCES product_category(id),
  CONSTRAINT ck_product_amount CHECK (price>=0 AND stock>=0 AND sales>=0 AND version>=0),
  CONSTRAINT ck_product_flags CHECK (status IN (0,1) AND deleted IN (0,1) AND is_new IN (0,1) AND is_recommended IN (0,1))
) ENGINE=InnoDB COMMENT='按商品维度管理库存';

CREATE TABLE product_spec (
  id BIGINT NOT NULL AUTO_INCREMENT,
  product_id BIGINT NOT NULL,
  group_code VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  group_name VARCHAR(32) NOT NULL,
  option_name VARCHAR(64) NOT NULL,
  price_delta DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  is_required TINYINT NOT NULL DEFAULT 1,
  is_default TINYINT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  sort INT NOT NULL DEFAULT 0,
  default_group VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin
    GENERATED ALWAYS AS (CASE WHEN is_default=1 AND status=1 THEN group_code ELSE NULL END) STORED,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_spec_option (product_id,group_code,option_name),
  UNIQUE KEY uk_spec_default (product_id,default_group),
  CONSTRAINT fk_spec_product FOREIGN KEY (product_id) REFERENCES product(id),
  CONSTRAINT ck_spec_flags CHECK (is_required IN (0,1) AND is_default IN (0,1) AND status IN (0,1)),
  CONSTRAINT ck_spec_price CHECK (price_delta>=0)
) ENGINE=InnoDB COMMENT='一行一个规格选项，同组名称与必选规则由业务层一致维护';

CREATE TABLE cart_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  spec_key CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  spec_option_ids JSON NOT NULL,
  quantity INT NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_cart_combination (user_id,product_id,spec_key),
  KEY idx_cart_product (product_id),
  CONSTRAINT fk_cart_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_cart_product FOREIGN KEY (product_id) REFERENCES product(id),
  CONSTRAINT ck_cart_quantity CHECK (quantity BETWEEN 1 AND 99)
) ENGINE=InnoDB COMMENT='spec_key为排序后选项ID列表的SHA256，无规格也使用稳定哈希';

CREATE TABLE user_address (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  contact_name VARCHAR(64) NOT NULL,
  phone VARCHAR(20) NOT NULL,
  province VARCHAR(32) NOT NULL DEFAULT '',
  city VARCHAR(32) NOT NULL DEFAULT '',
  district VARCHAR(32) NOT NULL DEFAULT '',
  detail_address VARCHAR(255) NOT NULL,
  is_default TINYINT NOT NULL DEFAULT 0,
  deleted TINYINT NOT NULL DEFAULT 0,
  default_user_id BIGINT GENERATED ALWAYS AS (CASE WHEN is_default=1 AND deleted=0 THEN user_id ELSE NULL END) STORED,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_address_default (default_user_id),
  KEY idx_address_user (user_id,deleted),
  CONSTRAINT fk_address_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT ck_address_flags CHECK (is_default IN (0,1) AND deleted IN (0,1))
) ENGINE=InnoDB COMMENT='每用户最多一个未删除的默认地址';

CREATE TABLE order_info (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_no VARCHAR(40) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  user_id BIGINT NOT NULL,
  request_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  request_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  goods_amount DECIMAL(10,2) NOT NULL,
  delivery_fee DECIMAL(10,2) NOT NULL,
  total_amount DECIMAL(10,2) NOT NULL,
  status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  address_snapshot JSON NOT NULL,
  remark VARCHAR(300) NOT NULL DEFAULT '',
  cancel_reason VARCHAR(300) NULL,
  version INT NOT NULL DEFAULT 0,
  delivered_at DATETIME(3) NULL,
  completed_at DATETIME(3) NULL,
  cancelled_at DATETIME(3) NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  UNIQUE KEY uk_order_request (user_id,request_id),
  KEY idx_order_user_time (user_id,created_at),
  KEY idx_order_status_time (status,created_at),
  CONSTRAINT fk_order_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT ck_order_amount CHECK (goods_amount>=0 AND delivery_fee>=0 AND total_amount=goods_amount+delivery_fee),
  CONSTRAINT ck_order_status CHECK (status IN ('PENDING','PREPARING','DELIVERING','DELIVERED','COMPLETED','CANCELLED')),
  CONSTRAINT ck_order_version CHECK (version>=0)
) ENGINE=InnoDB COMMENT='演示结算订单，不表示实际支付';

CREATE TABLE order_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  product_id BIGINT NOT NULL,
  product_name VARCHAR(100) NOT NULL,
  product_image VARCHAR(500) NOT NULL,
  unit_price DECIMAL(10,2) NOT NULL,
  quantity INT NOT NULL,
  line_amount DECIMAL(10,2) NOT NULL,
  spec_snapshot JSON NOT NULL,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_item_order (order_id),
  KEY idx_item_product (product_id),
  CONSTRAINT fk_item_order FOREIGN KEY (order_id) REFERENCES order_info(id),
  CONSTRAINT fk_item_product FOREIGN KEY (product_id) REFERENCES product(id),
  CONSTRAINT ck_item_amount CHECK (unit_price>=0 AND quantity BETWEEN 1 AND 99 AND line_amount=unit_price*quantity)
) ENGINE=InnoDB COMMENT='下单商品与规格快照';

CREATE TABLE order_status_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  before_status VARCHAR(24) NULL,
  after_status VARCHAR(24) NOT NULL,
  operator_id BIGINT NOT NULL,
  operator_role VARCHAR(16) NOT NULL,
  note VARCHAR(300) NOT NULL DEFAULT '',
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_status_order (order_id,created_at),
  KEY idx_status_operator (operator_id),
  CONSTRAINT fk_status_order FOREIGN KEY (order_id) REFERENCES order_info(id),
  CONSTRAINT fk_status_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id),
  CONSTRAINT ck_log_before CHECK (before_status IS NULL OR before_status IN ('PENDING','PREPARING','DELIVERING','DELIVERED','COMPLETED','CANCELLED')),
  CONSTRAINT ck_log_after CHECK (after_status IN ('PENDING','PREPARING','DELIVERING','DELIVERED','COMPLETED','CANCELLED')),
  CONSTRAINT ck_log_role CHECK (operator_role IN ('USER','ADMIN'))
) ENGINE=InnoDB COMMENT='订单创建与状态变更记录';

CREATE TABLE product_comment (
  id BIGINT NOT NULL AUTO_INCREMENT,
  order_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  score TINYINT NOT NULL,
  content VARCHAR(1000) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  UNIQUE KEY uk_comment_order (order_id),
  KEY idx_comment_user (user_id,created_at),
  CONSTRAINT fk_comment_order FOREIGN KEY (order_id) REFERENCES order_info(id),
  CONSTRAINT fk_comment_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT ck_comment_score CHECK (score BETWEEN 1 AND 5),
  CONSTRAINT ck_comment_status CHECK (status IN (0,1))
) ENGINE=InnoDB COMMENT='订单级评价，商品通过订单明细关联';

CREATE TABLE user_message (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  content VARCHAR(1000) NOT NULL,
  reply_content VARCHAR(1000) NULL,
  replied_by BIGINT NULL,
  replied_at DATETIME(3) NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_message_user (user_id,created_at),
  CONSTRAINT fk_message_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_message_admin FOREIGN KEY (replied_by) REFERENCES sys_user(id),
  CONSTRAINT ck_message_status CHECK (status IN (0,1))
) ENGINE=InnoDB COMMENT='用户留言与管理员回复';

CREATE TABLE banner (
  id BIGINT NOT NULL AUTO_INCREMENT,
  title VARCHAR(100) NOT NULL,
  image_url VARCHAR(500) NOT NULL,
  link_type VARCHAR(16) NOT NULL DEFAULT 'NONE',
  product_id BIGINT NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
  updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
  PRIMARY KEY (id),
  KEY idx_banner_display (status,sort),
  CONSTRAINT fk_banner_product FOREIGN KEY (product_id) REFERENCES product(id),
  CONSTRAINT ck_banner_link CHECK ((link_type='NONE' AND product_id IS NULL) OR (link_type='PRODUCT' AND product_id IS NOT NULL)),
  CONSTRAINT ck_banner_status CHECK (status IN (0,1))
) ENGINE=InnoDB COMMENT='首页轮播';
