# UniTrade Production MySQL 8.0 Schema (PTDA14 - Nhóm 14)
# Collation: utf8mb4_unicode_ci (Vietnamese diacritics support)
# Includes: FULLTEXT INDEX for US05 & Compound Index (university_id, category_id, price) for US06

CREATE DATABASE IF NOT EXISTS unitrade
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

USE unitrade;

CREATE TABLE IF NOT EXISTS universities (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(20) NOT NULL UNIQUE,
  name VARCHAR(150) NOT NULL,
  short_name VARCHAR(60) NOT NULL,
  email_domain VARCHAR(80),
  address VARCHAR(200),
  INDEX idx_universities_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS categories (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  slug VARCHAR(60) NOT NULL UNIQUE,
  name VARCHAR(100) NOT NULL,
  icon VARCHAR(40),
  description VARCHAR(255),
  INDEX idx_categories_slug (slug)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS users (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  email VARCHAR(150) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  full_name VARCHAR(120) NOT NULL,
  phone VARCHAR(20),
  avatar_url VARCHAR(500),
  university_id BIGINT,
  role VARCHAR(20) NOT NULL DEFAULT 'STUDENT',
  status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
  activation_code VARCHAR(64),
  email_verified BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_users_university FOREIGN KEY (university_id) REFERENCES universities(id),
  INDEX idx_users_email (email),
  INDEX idx_users_university (university_id),
  INDEX idx_users_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS products (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(20),
  title VARCHAR(200) NOT NULL,
  description TEXT NOT NULL,
  search_text TEXT NOT NULL,
  price BIGINT NOT NULL DEFAULT 0,
  listing_type VARCHAR(20) NOT NULL DEFAULT 'SELL',
  product_condition VARCHAR(30) NOT NULL DEFAULT 'LIKE_NEW_90',
  status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE',
  lock_reason VARCHAR(300),
  view_count BIGINT NOT NULL DEFAULT 0,
  seller_id BIGINT NOT NULL,
  category_id BIGINT NOT NULL,
  university_id BIGINT NOT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_products_seller FOREIGN KEY (seller_id) REFERENCES users(id),
  CONSTRAINT fk_products_category FOREIGN KEY (category_id) REFERENCES categories(id),
  CONSTRAINT fk_products_university FOREIGN KEY (university_id) REFERENCES universities(id),
  INDEX idx_products_uni_cat_price (university_id, category_id, price),
  INDEX idx_products_status_created (status, created_at),
  INDEX idx_products_seller (seller_id),
  INDEX idx_products_code (code),
  FULLTEXT INDEX ft_products_search (title, description, search_text)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS product_images (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  image_url VARCHAR(600) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  is_primary BOOLEAN NOT NULL DEFAULT FALSE,
  CONSTRAINT fk_product_images_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE,
  INDEX idx_product_images_product (product_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS reports (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  product_id BIGINT NOT NULL,
  reporter_id BIGINT NOT NULL,
  reason VARCHAR(30) NOT NULL,
  description VARCHAR(1000) NOT NULL,
  status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
  admin_note VARCHAR(500),
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  resolved_at TIMESTAMP NULL,
  CONSTRAINT fk_reports_product FOREIGN KEY (product_id) REFERENCES products(id) ON DELETE CASCADE,
  CONSTRAINT fk_reports_reporter FOREIGN KEY (reporter_id) REFERENCES users(id),
  CONSTRAINT uk_reports_reporter_product UNIQUE (reporter_id, product_id),
  INDEX idx_reports_product (product_id),
  INDEX idx_reports_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS notifications (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  title VARCHAR(180) NOT NULL,
  message VARCHAR(1000) NOT NULL,
  type VARCHAR(40) NOT NULL DEFAULT 'SYSTEM',
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  related_product_id BIGINT NULL,
  created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_notifications_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  INDEX idx_notifications_user_read (user_id, is_read, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
