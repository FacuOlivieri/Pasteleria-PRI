-- Esquema inicial de Pasteleria-PRI para MariaDB.
-- Se corre una sola vez, a mano, sobre una base VACIA. Si la base ya tiene tablas, no usarlo.
-- Lo generó Hibernate desde las entidades (2026-12-21), sin los "if exists" que MariaDB 10.4 rechaza. Ya incluye los cambios de
-- 012-montos-exactos.sql: ese script no se corre sobre una base creada con este.
-- El perfil prod no cambia tablas: todo cambio posterior en las entidades necesita su propio script.

create table clients (credentials_version integer, id_client bigint not null auto_increment, reset_expires_at datetime(6), reset_requested_at datetime(6), address varchar(255), city varchar(255), email varchar(255) not null, password varchar(255), phone varchar(255), reset_token_hash varchar(255), surname varchar(255), username varchar(255), role enum ('ADMIN','CLIENT'), primary key (id_client)) engine=InnoDB;
create table coupon_client_usages (uses integer, client_id bigint not null, coupon_id bigint not null, id bigint not null auto_increment, primary key (id)) engine=InnoDB;
create table coupons (active bit, discount_value decimal(10,2), expires_on date, max_discount decimal(10,2), per_client_limit integer, usage_limit integer, used_count integer, id_coupon bigint not null auto_increment, code varchar(20) not null, discount_type enum ('CAPPED_PERCENTAGE','FIXED_AMOUNT','PERCENTAGE'), primary key (id_coupon)) engine=InnoDB;
create table order_detail_products (quantity integer, subtotal decimal(15,2), unit_price decimal(10,2), id_order_detail bigint not null auto_increment, order_id bigint, product_id bigint, primary key (id_order_detail)) engine=InnoDB;
create table order_product_boxes (order_id bigint not null, product_box_id bigint not null) engine=InnoDB;
create table orders (discount_amount decimal(15,2), is_paid bit, order_date date, subtotal_amount decimal(15,2), client_id bigint, id_order bigint not null auto_increment, payment_id bigint, coupon_code varchar(255), destination_address varchar(255), recipient_email varchar(255), recipient_name varchar(255), recipient_phone varchar(255), order_state enum ('confirmation','delivery','output','preparation','received'), primary key (id_order)) engine=InnoDB;
create table payments (payment_amount decimal(15,2), id_payment bigint not null auto_increment, payment_type enum ('bankTransfer','cash','creditCard','mercadoPago'), primary key (id_payment)) engine=InnoDB;
create table product_box_products (product_box_id bigint not null, product_id bigint not null) engine=InnoDB;
create table product_boxes (total_price decimal(15,2), id_product_box bigint not null auto_increment, box_size enum ('large','medium','small'), box_type enum ('alfajor','mixed','square'), primary key (id_product_box)) engine=InnoDB;
create table product_images (image_order integer not null check ((image_order>=0)), product_id bigint not null, image_path varchar(255), primary key (image_order, product_id)) engine=InnoDB;
create table product_types (id_product_type bigint not null auto_increment, product_type_name varchar(255), primary key (id_product_type)) engine=InnoDB;
create table products (prod_price decimal(10,2), id_product bigint not null auto_increment, product_type_id bigint, prod_description varchar(255), prod_name varchar(255), primary key (id_product)) engine=InnoDB;
alter table clients add constraint UKsrv16ica2c1csub334bxjjb59 unique (email);
alter table coupon_client_usages add constraint UKq16bj9xig0slhi1n7qw0v1o74 unique (coupon_id, client_id);
alter table coupons add constraint UKeplt0kkm9yf2of2lnx6c1oy9b unique (code);
alter table orders add constraint UKhaujdjk1ohmeixjhnhslchrp1 unique (payment_id);
alter table coupon_client_usages add constraint FKv3851yadsvrnlx8d2mg80oow foreign key (coupon_id) references coupons (id_coupon);
alter table order_detail_products add constraint FK5l8k7nbfyutusxdcakf3e5xji foreign key (order_id) references orders (id_order);
alter table order_detail_products add constraint FKfqwc1yl5ec5o9trpg1osikn34 foreign key (product_id) references products (id_product);
alter table order_product_boxes add constraint FKbor0y2gpxpcx4aloj890y1qk8 foreign key (product_box_id) references product_boxes (id_product_box);
alter table order_product_boxes add constraint FKd71quo2ufedve8qbydx73xl4k foreign key (order_id) references orders (id_order);
alter table orders add constraint FKm2dep9derpoaehshbkkatam3v foreign key (client_id) references clients (id_client);
alter table orders add constraint FK8aol9f99s97mtyhij0tvfj41f foreign key (payment_id) references payments (id_payment);
alter table product_box_products add constraint FKebg4q79xv3td3nhcvumf46c6t foreign key (product_id) references products (id_product);
alter table product_box_products add constraint FKf0k5g6vms4dx9v3t8bubuejiq foreign key (product_box_id) references product_boxes (id_product_box);
alter table product_images add constraint FKqnq71xsohugpqwf3c9gxmsuy foreign key (product_id) references products (id_product);
alter table products add constraint FKrv6og3b2qlahvka0bxn7btyqd foreign key (product_type_id) references product_types (id_product_type);
