-- =====================================================================
-- Migración 012: montos de DOUBLE a DECIMAL (spec 012, RF-17 y RF-18)
-- MariaDB / MySQL de XAMPP. Se corre una sola vez, a mano.
--
-- EJECUTAR PASO POR PASO, con la aplicación DETENIDA.
-- Los pasos 2, 3 y 4 (los que modifican datos) están dentro de un bloque
-- comentado: si se ejecuta el archivo entero, solo se hacen los chequeos.
-- Cuando los pasos 0 y 1 estén bien, copiar las sentencias de ese bloque
-- y ejecutarlas.
--
-- Los ALTER TABLE no se pueden deshacer con ROLLBACK. Si algo sale mal,
-- se restaura el backup del paso 0.
-- =====================================================================


-- ---------------------------------------------------------------------
-- PASO 0. Backup y confirmación de nombres
-- ---------------------------------------------------------------------
-- En una consola (no en el cliente SQL). Si root no tiene contraseña,
-- quitar -p:
--
--   C:\xampp\mysql\bin\mysqldump.exe -u root -p --single-transaction --result-file=pasteleria_db_antes_012.sql pasteleria_db
--
-- Comprobar que el archivo se creó y no está vacío antes de seguir.
-- Para restaurar:
--
--   C:\xampp\mysql\bin\mysql.exe -u root -p pasteleria_db -e "source pasteleria_db_antes_012.sql"

USE pasteleria_db;

-- Deben existir las 5 columnas. Hoy el tipo es DOUBLE y "Null" dice YES.
-- Si algo no coincide, parar y consultar.
SHOW COLUMNS FROM products WHERE Field = 'prod_price';
SHOW COLUMNS FROM order_detail_products WHERE Field IN ('unit_price', 'subtotal');
SHOW COLUMNS FROM payments WHERE Field = 'payment_amount';
SHOW COLUMNS FROM product_boxes WHERE Field = 'total_price';


-- ---------------------------------------------------------------------
-- PASO 1. Chequeo previo (solo lectura)
-- ---------------------------------------------------------------------

-- 1a. Productos sin precio o con precio <= 0. Debe devolver CERO filas.
-- Si aparece alguno, cargarle el precio a mano (desde el panel o con un
-- UPDATE por id_product) y repetir este chequeo antes de seguir.
SELECT id_product, prod_name, prod_price
FROM products
WHERE prod_price IS NULL OR prod_price <= 0;

-- 1b. Valores que no entran en el tipo final. Debe devolver CERO filas.
SELECT 'products.prod_price' AS columna, id_product AS id, prod_price AS valor
FROM products WHERE ABS(prod_price) > 99999999.99
UNION ALL
SELECT 'order_detail_products.unit_price', id_order_detail, unit_price
FROM order_detail_products WHERE ABS(unit_price) > 99999999.99
UNION ALL
SELECT 'order_detail_products.subtotal', id_order_detail, subtotal
FROM order_detail_products WHERE ABS(subtotal) > 9999999999999.99
UNION ALL
SELECT 'payments.payment_amount', id_payment, payment_amount
FROM payments WHERE ABS(payment_amount) > 9999999999999.99
UNION ALL
SELECT 'product_boxes.total_price', id_product_box, total_price
FROM product_boxes WHERE ABS(total_price) > 9999999999999.99;

-- 1c. Conteos y sumas. ANOTAR o guardar este resultado.
-- "suma_esperada" es la suma que debe quedar después de la migración.
SELECT 'products.prod_price' AS columna,
       COUNT(*) AS filas, COUNT(prod_price) AS con_valor,
       SUM(prod_price) AS suma_actual,
       SUM(ROUND(CAST(prod_price AS DECIMAL(25,10)), 2)) AS suma_esperada
FROM products
UNION ALL
SELECT 'order_detail_products.unit_price', COUNT(*), COUNT(unit_price), SUM(unit_price),
       SUM(ROUND(CAST(unit_price AS DECIMAL(25,10)), 2))
FROM order_detail_products
UNION ALL
SELECT 'order_detail_products.subtotal', COUNT(*), COUNT(subtotal), SUM(subtotal),
       SUM(ROUND(CAST(subtotal AS DECIMAL(25,10)), 2))
FROM order_detail_products
UNION ALL
SELECT 'payments.payment_amount', COUNT(*), COUNT(payment_amount), SUM(payment_amount),
       SUM(ROUND(CAST(payment_amount AS DECIMAL(25,10)), 2))
FROM payments
UNION ALL
SELECT 'product_boxes.total_price', COUNT(*), COUNT(total_price), SUM(total_price),
       SUM(ROUND(CAST(total_price AS DECIMAL(25,10)), 2))
FROM product_boxes;

-- 1d. Filas con más de 2 decimales: son las que el paso 3 va a redondear.
-- Puede haber algunas (ruido de coma flotante, como 0.30000000000000004).
SELECT 'products.prod_price' AS columna, id_product AS id, prod_price AS valor
FROM products WHERE prod_price <> ROUND(prod_price, 2)
UNION ALL
SELECT 'order_detail_products.unit_price', id_order_detail, unit_price
FROM order_detail_products WHERE unit_price <> ROUND(unit_price, 2)
UNION ALL
SELECT 'order_detail_products.subtotal', id_order_detail, subtotal
FROM order_detail_products WHERE subtotal <> ROUND(subtotal, 2)
UNION ALL
SELECT 'payments.payment_amount', id_payment, payment_amount
FROM payments WHERE payment_amount <> ROUND(payment_amount, 2)
UNION ALL
SELECT 'product_boxes.total_price', id_product_box, total_price
FROM product_boxes WHERE total_price <> ROUND(total_price, 2);

-- 1e. Prueba del redondeo en una tabla temporal (no toca datos reales).
-- Ejecutar estas líneas JUNTAS: la tabla temporal solo existe en la
-- conexión actual. El resultado debe ser 10.01.
-- Si da 10.00, PARAR y consultar: no ejecutar los pasos 2 a 4.
DROP TEMPORARY TABLE IF EXISTS tmp_012_redondeo;
CREATE TEMPORARY TABLE tmp_012_redondeo (monto DOUBLE);
INSERT INTO tmp_012_redondeo (monto) VALUES (10.005);
ALTER TABLE tmp_012_redondeo MODIFY monto DECIMAL(25,10);
UPDATE tmp_012_redondeo SET monto = ROUND(monto, 2);
ALTER TABLE tmp_012_redondeo MODIFY monto DECIMAL(10,2);
SELECT monto AS debe_ser_10_01 FROM tmp_012_redondeo;
DROP TEMPORARY TABLE tmp_012_redondeo;


-- ---------------------------------------------------------------------
-- PASOS 2 a 4. MODIFICAN DATOS
-- Seguir solo si: hay backup, 1a y 1b no devolvieron filas, 1c está
-- anotado y 1e dio 10.01.
-- Copiar las sentencias que están entre las marcas de comentario y
-- ejecutarlas en orden. Ante el primer error, parar y consultar.
-- ---------------------------------------------------------------------
/*
USE pasteleria_db;

-- Para que un valor fuera de rango dé error en vez de recortarse en silencio.
SET SESSION sql_mode = 'STRICT_ALL_TABLES';

-- PASO 2. De DOUBLE a un decimal amplio, sin perder dígitos.
-- (Pasar directo a 2 decimales redondea el valor binario: 10.005 daría 10.00.)
ALTER TABLE products MODIFY prod_price DECIMAL(25,10);
ALTER TABLE order_detail_products
    MODIFY unit_price DECIMAL(25,10),
    MODIFY subtotal DECIMAL(25,10);
ALTER TABLE payments MODIFY payment_amount DECIMAL(25,10);
ALTER TABLE product_boxes MODIFY total_price DECIMAL(25,10);

-- PASO 3. Redondeo al centavo (la mitad hacia arriba).
UPDATE products SET prod_price = ROUND(prod_price, 2);
UPDATE order_detail_products
    SET unit_price = ROUND(unit_price, 2),
        subtotal = ROUND(subtotal, 2);
UPDATE payments SET payment_amount = ROUND(payment_amount, 2);
UPDATE product_boxes SET total_price = ROUND(total_price, 2);

-- PASO 4. Tipos finales.
ALTER TABLE products MODIFY prod_price DECIMAL(10,2);
ALTER TABLE order_detail_products
    MODIFY unit_price DECIMAL(10,2),
    MODIFY subtotal DECIMAL(15,2);
ALTER TABLE payments MODIFY payment_amount DECIMAL(15,2);
ALTER TABLE product_boxes MODIFY total_price DECIMAL(15,2);
*/


-- ---------------------------------------------------------------------
-- PASO 5. Verificación (solo lectura). Ejecutar DESPUÉS del paso 4.
-- ---------------------------------------------------------------------

-- Tipos esperados: prod_price y unit_price decimal(10,2);
-- subtotal, payment_amount y total_price decimal(15,2).
SHOW COLUMNS FROM products WHERE Field = 'prod_price';
SHOW COLUMNS FROM order_detail_products WHERE Field IN ('unit_price', 'subtotal');
SHOW COLUMNS FROM payments WHERE Field = 'payment_amount';
SHOW COLUMNS FROM product_boxes WHERE Field = 'total_price';

-- Comparar con 1c: "filas" y "con_valor" iguales; "suma" igual a
-- "suma_esperada" (y distinta de "suma_actual" solo en centavos de ruido).
SELECT 'products.prod_price' AS columna,
       COUNT(*) AS filas, COUNT(prod_price) AS con_valor, SUM(prod_price) AS suma
FROM products
UNION ALL
SELECT 'order_detail_products.unit_price', COUNT(*), COUNT(unit_price), SUM(unit_price)
FROM order_detail_products
UNION ALL
SELECT 'order_detail_products.subtotal', COUNT(*), COUNT(subtotal), SUM(subtotal)
FROM order_detail_products
UNION ALL
SELECT 'payments.payment_amount', COUNT(*), COUNT(payment_amount), SUM(payment_amount)
FROM payments
UNION ALL
SELECT 'product_boxes.total_price', COUNT(*), COUNT(total_price), SUM(total_price)
FROM product_boxes;

-- Por último: arrancar la app con el perfil "local" y revisar que un pedido
-- viejo muestre los mismos montos que antes.
