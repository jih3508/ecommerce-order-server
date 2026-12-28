-- 측정용 데이터. 난수 대신 CRC32를 써서 언제 돌려도 같은 데이터가 나온다.
SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

INSERT INTO `user` (id, name, user_id)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i+1 FROM n WHERE i < 14000)
SELECT i, CONCAT('테스트사용자', i), CONCAT('user', i) FROM n;

INSERT INTO product (id, name, product_number, price, category)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i+1 FROM n WHERE i < 100)
SELECT i, CONCAT('상품', i), CONCAT('P', LPAD(i,4,'0')), 1000*i, ELT(1+i%3,'FOOD','ELECTRONIC_DEVICES','ETC') FROM n;

INSERT INTO coupon (id, coupon_number, quantity, type, discount_price, start_date_time, end_date_time)
SELECT id, CONCAT('C', LPAD(id,4,'0')), 1000000, 'FLAT', 1000, '2024-01-01', '2030-12-31' FROM product;

-- 사용자 1명당 쿠폰 약 72장, 모두 약 100만 건. 약 30%가 미사용
INSERT INTO user_coupon (user_id, coupon_id, is_used)
SELECT u.id, c.id, CRC32(CONCAT(u.id,'-used-',c.id)) % 10 >= 3
FROM coupon c JOIN `user` u
WHERE CRC32(CONCAT(u.id,'-has-',c.id)) % 100 < 72;

-- 1,000일 x 상품 100개 = 10만 건
INSERT INTO product_rank (product_id, rank_date, `rank`, total_quantity)
WITH RECURSIVE d AS (SELECT 0 i UNION ALL SELECT i+1 FROM d WHERE i < 999)
SELECT p.id, CURDATE() - INTERVAL d.i DAY, ROW_NUMBER() OVER (PARTITION BY d.i ORDER BY CRC32(CONCAT(d.i,'-',p.id))), 100
FROM d JOIN product p;

-- 포인트 100만 건(외래키 검사를 끄고 사용자 번호만 채운다)
INSERT INTO point (user_id, point)
WITH RECURSIVE n AS (SELECT 1 i UNION ALL SELECT i+1 FROM n WHERE i < 1000000)
SELECT i, 10000 FROM n;

-- 비교용: 인덱스가 기본키뿐인 같은 데이터
CREATE TABLE user_coupon_no_index (PRIMARY KEY (id)) AS SELECT * FROM user_coupon;
CREATE TABLE product_rank_no_index (PRIMARY KEY (id)) AS SELECT * FROM product_rank;
CREATE TABLE point_no_index (PRIMARY KEY (id)) AS SELECT * FROM point;
-- 비교용: 보고서가 추천한 복합 인덱스
CREATE TABLE user_coupon_composite (PRIMARY KEY (id), KEY idx_user_coupon_user_used (user_id, is_used)) AS SELECT * FROM user_coupon;
CREATE TABLE product_rank_composite (PRIMARY KEY (id), KEY idx_rank_date_rank (rank_date, `rank`)) AS SELECT * FROM product_rank;

SET FOREIGN_KEY_CHECKS = 1;
ANALYZE TABLE user_coupon, user_coupon_no_index, user_coupon_composite, product_rank, product_rank_no_index, product_rank_composite, point, point_no_index;
