-- =====================================================================
-- Esquema base SOLO para CI (MySQL efímero de docker-compose-ci.yml).
--
-- Las migraciones de Flyway (V1..Vn) asumen que las tablas ya existen,
-- igual que en producción, donde las creó Hibernate (ddl-auto: update).
-- En una BD vacía la V1 fallaría, así que este script crea las tablas
-- antes de arrancar la app. Generado con Hibernate a partir de las
-- entidades JPA (mysqldump --no-data). Columnas nuevas de entidades
-- las sigue añadiendo Hibernate; no hace falta regenerarlo salvo que
-- una migración nueva dependa de una tabla nueva.
-- Estado previo a las migraciones: sin las columnas que añaden V4
-- (recurrence_end_date) y V8 (privacy_policy_accepted) ni los índices de V7.
-- =====================================================================

SET FOREIGN_KEY_CHECKS = 0;

CREATE TABLE `bank_accounts` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `account_name` varchar(255) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `current_balance` decimal(38,2) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `FKahrj5m84hfc167gpma9vcwe0j` (`user_id`),
  CONSTRAINT `FKahrj5m84hfc167gpma9vcwe0j` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `categories` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `color` varchar(255) NOT NULL,
  `icon` varchar(10) NOT NULL,
  `is_default` bit(1) NOT NULL,
  `name` varchar(20) NOT NULL,
  `type` enum('EXPENSE','INCOME') NOT NULL,
  `user_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKghuylkwuedgl2qahxjt8g41kb` (`user_id`),
  CONSTRAINT `FKghuylkwuedgl2qahxjt8g41kb` FOREIGN KEY (`user_id`) REFERENCES `users` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `debts` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` decimal(38,2) DEFAULT NULL,
  `is_paid` bit(1) DEFAULT NULL,
  `name` varchar(255) DEFAULT NULL,
  `transaction_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FK6r6px8rrxh76bg8wtusn4uulc` (`transaction_id`),
  CONSTRAINT `FK6r6px8rrxh76bg8wtusn4uulc` FOREIGN KEY (`transaction_id`) REFERENCES `transactions` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `transactions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` decimal(10,2) NOT NULL,
  `before_balance` decimal(10,2) DEFAULT NULL,
  `date` date NOT NULL,
  `description` varchar(100) DEFAULT NULL,
  `effective_amount` decimal(10,2) DEFAULT NULL,
  `exclude_from_stats` bit(1) NOT NULL,
  `image_data` longblob,
  `image_name` varchar(255) DEFAULT NULL,
  `image_type` varchar(100) DEFAULT NULL,
  `is_recurring_series_parent` bit(1) NOT NULL,
  `next_recurrence_date` date DEFAULT NULL,
  `recurrence` enum('DAILY','MONTHLY','NONE','WEEKLY','YEARLY') NOT NULL,
  `title` varchar(30) NOT NULL,
  `type` enum('EXPENSE','INCOME') NOT NULL,
  `account_id` bigint NOT NULL,
  `category_id` bigint NOT NULL,
  `parent_id` bigint DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `FKe75l92ybte758l9mbevfub06s` (`account_id`),
  KEY `FKsqqi7sneo04kast0o138h19mv` (`category_id`),
  KEY `FK76hynkv9ne080xtfyi8ig6hlf` (`parent_id`),
  CONSTRAINT `FK76hynkv9ne080xtfyi8ig6hlf` FOREIGN KEY (`parent_id`) REFERENCES `transactions` (`id`),
  CONSTRAINT `FKe75l92ybte758l9mbevfub06s` FOREIGN KEY (`account_id`) REFERENCES `bank_accounts` (`id`),
  CONSTRAINT `FKsqqi7sneo04kast0o138h19mv` FOREIGN KEY (`category_id`) REFERENCES `categories` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE `users` (
  `user_id` bigint NOT NULL AUTO_INCREMENT,
  `user_email` varchar(255) NOT NULL,
  `user_hashed_password` varchar(255) NOT NULL,
  `user_name` varchar(255) NOT NULL,
  PRIMARY KEY (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SET FOREIGN_KEY_CHECKS = 1;
