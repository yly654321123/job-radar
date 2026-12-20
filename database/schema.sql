-- ============================================================
-- 岗位雷达 JobRadar 数据库初始化脚本
-- MySQL 8.0+ / utf8mb4
-- 使用方式：mysql -uroot -p < schema.sql  然后执行 data.sql
-- ============================================================
CREATE DATABASE IF NOT EXISTS job_radar DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE job_radar;

SET FOREIGN_KEY_CHECKS = 0;
DROP TABLE IF EXISTS ai_call_log;
DROP TABLE IF EXISTS prep_question;
DROP TABLE IF EXISTS match_item;
DROP TABLE IF EXISTS match_analysis;
DROP TABLE IF EXISTS interview;
DROP TABLE IF EXISTS application_event;
DROP TABLE IF EXISTS application;
DROP TABLE IF EXISTS job_requirement;
DROP TABLE IF EXISTS job;
DROP TABLE IF EXISTS resume_skill;
DROP TABLE IF EXISTS skill;
DROP TABLE IF EXISTS resume;
DROP TABLE IF EXISTS sys_user;
SET FOREIGN_KEY_CHECKS = 1;

-- 1. 用户
CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(50) DEFAULT '',
  email VARCHAR(100) DEFAULT '',
  role VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT 'USER/ADMIN',
  target_role VARCHAR(100) DEFAULT '' COMMENT '目标岗位',
  target_city VARCHAR(60) DEFAULT '' COMMENT '目标城市',
  expected_salary_min INT NULL,
  expected_salary_max INT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';

-- 2. 简历（每一条记录是一个不可变版本，编辑另存为新版本）
CREATE TABLE resume (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  title VARCHAR(120) NOT NULL,
  version_no INT NOT NULL DEFAULT 1,
  is_default TINYINT NOT NULL DEFAULT 0,
  original_file_name VARCHAR(255) DEFAULT '',
  file_path VARCHAR(500) DEFAULT '',
  raw_text MEDIUMTEXT NOT NULL,
  parsed_json JSON NULL,
  content_hash CHAR(64) NOT NULL DEFAULT '',
  parse_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PARSED/FAILED',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_resume_user (user_id),
  CONSTRAINT fk_resume_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='简历版本';

-- 3. 技能词典
CREATE TABLE skill (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(80) NOT NULL,
  aliases VARCHAR(500) DEFAULT '' COMMENT '逗号分隔的别名',
  category VARCHAR(50) DEFAULT '通用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_skill_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='标准技能词典';

-- 4. 简历技能
CREATE TABLE resume_skill (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  resume_id BIGINT NOT NULL,
  skill_id BIGINT NULL,
  raw_name VARCHAR(100) NOT NULL,
  evidence_text VARCHAR(600) DEFAULT '',
  source VARCHAR(20) NOT NULL DEFAULT 'AI' COMMENT 'AI/RULE/MANUAL',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_rs_resume (resume_id),
  KEY idx_rs_skill (skill_id),
  CONSTRAINT fk_rs_resume FOREIGN KEY (resume_id) REFERENCES resume(id) ON DELETE CASCADE,
  CONSTRAINT fk_rs_skill FOREIGN KEY (skill_id) REFERENCES skill(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='简历-技能';

-- 5. 岗位（个人投递的 JD 记录）
CREATE TABLE job (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  company VARCHAR(120) NOT NULL DEFAULT '',
  job_title VARCHAR(120) NOT NULL DEFAULT '',
  city VARCHAR(60) DEFAULT '',
  salary_min INT NULL,
  salary_max INT NULL,
  source_url VARCHAR(600) DEFAULT '',
  jd_raw MEDIUMTEXT NOT NULL,
  jd_hash CHAR(64) NOT NULL DEFAULT '',
  parse_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PARSED/FAILED',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_job_user (user_id),
  CONSTRAINT fk_job_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='岗位JD';

-- 6. 岗位要求
CREATE TABLE job_requirement (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  job_id BIGINT NOT NULL,
  req_type VARCHAR(10) NOT NULL DEFAULT 'MUST' COMMENT 'MUST/NICE',
  category VARCHAR(20) NOT NULL DEFAULT 'OTHER' COMMENT 'SKILL/EXPERIENCE/EDUCATION/CERTIFICATE/SOFT/OTHER',
  skill_id BIGINT NULL,
  content VARCHAR(500) NOT NULL,
  weight DECIMAL(4,1) NOT NULL DEFAULT 3.0,
  sort_no INT NOT NULL DEFAULT 0,
  KEY idx_req_job (job_id),
  KEY idx_req_skill (skill_id),
  CONSTRAINT fk_req_job FOREIGN KEY (job_id) REFERENCES job(id) ON DELETE CASCADE,
  CONSTRAINT fk_req_skill FOREIGN KEY (skill_id) REFERENCES skill(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='JD结构化要求';

-- 7. 投递（与岗位一对一）
CREATE TABLE application (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  job_id BIGINT NOT NULL,
  resume_id BIGINT NULL,
  stage VARCHAR(20) NOT NULL DEFAULT 'TO_APPLY' COMMENT 'TO_APPLY/APPLIED/WRITTEN_TEST/INTERVIEW/OFFER/REJECTED/WITHDRAWN',
  next_action_at DATETIME NULL,
  next_action_note VARCHAR(300) DEFAULT '',
  closed_reason VARCHAR(300) DEFAULT '',
  applied_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_app_job (job_id),
  KEY idx_app_user_stage (user_id, stage, next_action_at),
  CONSTRAINT fk_app_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
  CONSTRAINT fk_app_job FOREIGN KEY (job_id) REFERENCES job(id) ON DELETE CASCADE,
  CONSTRAINT fk_app_resume FOREIGN KEY (resume_id) REFERENCES resume(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='投递记录';

-- 8. 投递事件（只追加）
CREATE TABLE application_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  application_id BIGINT NOT NULL,
  from_stage VARCHAR(20) NULL,
  to_stage VARCHAR(20) NULL,
  note VARCHAR(500) DEFAULT '',
  happened_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_event_app (application_id, happened_at),
  CONSTRAINT fk_event_app FOREIGN KEY (application_id) REFERENCES application(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='投递状态流转日志';

-- 9. 面试
CREATE TABLE interview (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  application_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  round_no INT NOT NULL DEFAULT 1,
  interview_time DATETIME NOT NULL,
  format VARCHAR(30) DEFAULT '视频面试',
  notes TEXT NULL,
  result VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/PASSED/FAILED',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_interview_user_time (user_id, interview_time),
  KEY idx_interview_app (application_id),
  CONSTRAINT fk_interview_app FOREIGN KEY (application_id) REFERENCES application(id) ON DELETE CASCADE,
  CONSTRAINT fk_interview_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='面试日程';

-- 10. 匹配分析任务
CREATE TABLE match_analysis (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  job_id BIGINT NOT NULL,
  resume_id BIGINT NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PROCESSING' COMMENT 'PROCESSING/SUCCESS/FAILED',
  total_score DECIMAL(5,1) NULL,
  dimension_json JSON NULL,
  prompt_version VARCHAR(20) DEFAULT 'v1',
  jd_hash CHAR(64) DEFAULT '',
  resume_hash CHAR(64) DEFAULT '',
  model VARCHAR(80) DEFAULT '',
  engine VARCHAR(20) DEFAULT 'RULE' COMMENT 'AI/RULE',
  error_msg VARCHAR(600) DEFAULT '',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  finished_at DATETIME NULL,
  KEY idx_analysis_job_resume (job_id, resume_id, created_at),
  KEY idx_analysis_user (user_id),
  CONSTRAINT fk_analysis_user FOREIGN KEY (user_id) REFERENCES sys_user(id) ON DELETE CASCADE,
  CONSTRAINT fk_analysis_job FOREIGN KEY (job_id) REFERENCES job(id) ON DELETE CASCADE,
  CONSTRAINT fk_analysis_resume FOREIGN KEY (resume_id) REFERENCES resume(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='匹配分析';

-- 11. 匹配明细
CREATE TABLE match_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  analysis_id BIGINT NOT NULL,
  requirement_id BIGINT NULL,
  match_level VARCHAR(10) NOT NULL DEFAULT 'GAP' COMMENT 'MATCH/PARTIAL/GAP',
  evidence_quote VARCHAR(1000) DEFAULT '',
  evidence_verified TINYINT NOT NULL DEFAULT 0,
  gap_advice VARCHAR(600) DEFAULT '',
  weight DECIMAL(4,1) NOT NULL DEFAULT 3.0,
  req_type VARCHAR(10) NOT NULL DEFAULT 'MUST',
  req_content VARCHAR(500) NOT NULL DEFAULT '' COMMENT '要求内容快照(防要求被改后历史失效)',
  req_category VARCHAR(20) NOT NULL DEFAULT 'OTHER' COMMENT '要求类别快照',
  UNIQUE KEY uk_item_analysis_req (analysis_id, requirement_id),
  KEY idx_item_analysis (analysis_id),
  CONSTRAINT fk_item_analysis FOREIGN KEY (analysis_id) REFERENCES match_analysis(id) ON DELETE CASCADE,
  CONSTRAINT fk_item_req FOREIGN KEY (requirement_id) REFERENCES job_requirement(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='匹配明细(证据化)';

-- 12. 面试准备题
CREATE TABLE prep_question (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  analysis_id BIGINT NULL,
  job_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  type VARCHAR(20) NOT NULL DEFAULT 'TECH' COMMENT 'TECH/BEHAVIOR/PROJECT/GAP',
  question VARCHAR(600) NOT NULL,
  answer_outline TEXT NULL,
  source VARCHAR(20) NOT NULL DEFAULT 'AI' COMMENT 'AI/RULE/MANUAL',
  mastery_status VARCHAR(20) NOT NULL DEFAULT 'NEW' COMMENT 'NEW/READY/WEAK',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_question_job (job_id),
  CONSTRAINT fk_question_job FOREIGN KEY (job_id) REFERENCES job(id) ON DELETE CASCADE,
  CONSTRAINT fk_question_analysis FOREIGN KEY (analysis_id) REFERENCES match_analysis(id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='面试准备题';

-- 13. AI 调用日志
CREATE TABLE ai_call_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NULL,
  scene VARCHAR(30) NOT NULL,
  model VARCHAR(80) DEFAULT '',
  prompt_tokens INT DEFAULT 0,
  completion_tokens INT DEFAULT 0,
  latency_ms INT DEFAULT 0,
  success TINYINT NOT NULL DEFAULT 1,
  error_code VARCHAR(300) DEFAULT '',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_ai_log_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='AI调用日志';
