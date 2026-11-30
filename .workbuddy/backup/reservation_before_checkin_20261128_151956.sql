-- MySQL dump 10.13  Distrib 8.0.21, for Win64 (x86_64)
--
-- Host: localhost    Database: study_room
-- ------------------------------------------------------
-- Server version	8.0.21

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Table structure for table `reservation`
--

DROP TABLE IF EXISTS `reservation`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `reservation` (
  `id` bigint unsigned NOT NULL AUTO_INCREMENT COMMENT '预约 id',
  `user_id` bigint unsigned NOT NULL COMMENT '用户 id（身份来源取 JWT uid，不取请求参数）【逻辑外键 → user.id；原 ON DELETE RESTRICT，禁止物理删，DB 无外键约束】',
  `room_id` bigint unsigned NOT NULL COMMENT '自习室 id（提交时须与 seat.room_id 一致，否则 HTTP 400）【逻辑外键 → room.id；原 ON DELETE RESTRICT，DB 无外键约束】',
  `seat_id` bigint unsigned NOT NULL COMMENT '座位 id（唯一键以此为准；无 seat_no 冗余字段）【逻辑外键 → seat.id；原 ON DELETE RESTRICT，DB 无外键约束；已补 idx_seat】',
  `reserve_date` date NOT NULL COMMENT '预约自然日',
  `time_slot` tinyint unsigned NOT NULL COMMENT '时段编码 1/2/3',
  `reserve_status` tinyint unsigned NOT NULL DEFAULT '0' COMMENT '0 待使用 / 1 已完成 / 2 已取消 / 3 已释放',
  `settle_time` datetime DEFAULT NULL COMMENT '结单时刻，普通字段（非生成列）；仅 reserve_status=1 有值，定时结单写 NOW()，趋势图 type=used 按此分组',
  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `active_key` varchar(64) COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS ((case when (`reserve_status` = 0) then concat(`seat_id`,_utf8mb4'_',`reserve_date`,_utf8mb4'_',`time_slot`) else NULL end)) STORED COMMENT '座位维度键：座位+日期+时段，防同一座位同时段超卖',
  `user_active_key` varchar(64) COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS ((case when (`reserve_status` = 0) then concat(`user_id`,_utf8mb4'_',`reserve_date`,_utf8mb4'_',`time_slot`) else NULL end)) STORED COMMENT '用户维度键：用户+日期+时段，防同一用户占多个座位',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_active` (`active_key`),
  UNIQUE KEY `uk_user_active` (`user_active_key`),
  KEY `idx_user_date` (`user_id`,`reserve_date`),
  KEY `idx_room_date` (`room_id`,`reserve_date`),
  KEY `idx_seat` (`seat_id`),
  KEY `idx_status_settle` (`reserve_status`,`settle_time`),
  KEY `idx_create` (`create_time`)
) ENGINE=InnoDB AUTO_INCREMENT=140 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='预约（核心表：双 STORED 生成列唯一索引防超卖）';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `reservation`
--

LOCK TABLES `reservation` WRITE;
/*!40000 ALTER TABLE `reservation` DISABLE KEYS */;
INSERT INTO `reservation` (`id`, `user_id`, `room_id`, `seat_id`, `reserve_date`, `time_slot`, `reserve_status`, `settle_time`, `create_time`) VALUES (1,1,7,33,'2026-11-23',1,2,NULL,'2026-11-22 16:47:23'),(2,1,1,1,'2026-11-23',1,2,NULL,'2026-11-22 16:48:14'),(6,2,2,13,'2026-11-23',1,2,NULL,'2026-11-22 16:48:15'),(7,2,1,1,'2026-11-23',1,2,NULL,'2026-11-22 16:48:15'),(8,10,1,12,'2026-11-23',2,2,NULL,'2026-11-22 16:48:22'),(22,1,1,1,'2026-11-23',1,2,NULL,'2026-11-22 16:53:47'),(26,2,2,13,'2026-11-23',1,2,NULL,'2026-11-22 16:53:47'),(27,2,1,1,'2026-11-23',1,2,NULL,'2026-11-22 16:53:47'),(28,10,1,12,'2026-11-23',2,2,NULL,'2026-11-22 16:53:54'),(38,1,1,1,'2026-11-24',3,2,NULL,'2026-11-22 17:09:29'),(40,1,1,1,'2026-11-24',3,2,NULL,'2026-11-22 17:09:45'),(42,1,1,2,'2026-11-24',3,2,NULL,'2026-11-22 17:09:46'),(44,1,1,1,'2026-11-24',3,2,NULL,'2026-11-22 17:09:57'),(46,1,1,2,'2026-11-24',3,2,NULL,'2026-11-22 17:09:58'),(48,1,12,61,'2026-11-23',1,2,NULL,'2026-11-22 17:10:08'),(49,1,1,1,'2026-11-23',1,2,NULL,'2026-11-22 17:10:10'),(53,2,2,13,'2026-11-23',1,2,NULL,'2026-11-22 17:10:10'),(54,2,1,1,'2026-11-23',1,2,NULL,'2026-11-22 17:10:10'),(55,3,1,12,'2026-11-23',2,2,NULL,'2026-11-22 17:10:16'),(65,1,13,67,'2026-11-23',1,2,NULL,'2026-11-22 17:10:32'),(66,1,1,1,'2026-11-24',3,2,NULL,'2026-11-22 17:13:24'),(68,1,1,2,'2026-11-24',3,2,NULL,'2026-11-22 17:13:25'),(70,1,14,73,'2026-11-23',1,2,NULL,'2026-11-22 17:13:30'),(71,1,1,1,'2026-11-24',3,2,NULL,'2026-11-22 17:30:35'),(73,1,1,2,'2026-11-24',3,2,NULL,'2026-11-22 17:30:36'),(75,1,15,79,'2026-11-23',1,2,NULL,'2026-11-22 17:30:42'),(76,1,1,1,'2026-11-23',1,2,NULL,'2026-11-22 17:30:46'),(80,2,2,13,'2026-11-23',1,2,NULL,'2026-11-22 17:30:46'),(81,2,1,1,'2026-11-23',1,2,NULL,'2026-11-22 17:30:46'),(82,9,1,12,'2026-11-23',2,0,NULL,'2026-11-22 17:30:53'),(104,138,1,3,'2026-11-27',1,2,NULL,'2026-11-26 17:00:37'),(107,138,1,3,'2026-11-26',3,2,NULL,'2026-11-26 17:05:39'),(112,141,1,1,'2026-11-26',3,2,NULL,'2026-11-26 17:58:29'),(138,141,1,6,'2026-11-28',2,0,NULL,'2026-11-28 10:53:59'),(139,141,25,99,'2026-11-28',3,0,NULL,'2026-11-28 13:38:41');
/*!40000 ALTER TABLE `reservation` ENABLE KEYS */;
UNLOCK TABLES;
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-11-28 15:19:56
