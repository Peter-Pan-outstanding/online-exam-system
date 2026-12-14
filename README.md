# 在线考试系统（控制台版）

《面向对象程序设计》课程小组项目 · 纯 Java SE 控制台应用

## 一、项目简介

基于 **Java SE 8 + JDBC + MySQL 8.0** 的控制台版在线考试系统，不使用任何前端技术（无 HTML/CSS/JS）。

支持两种角色：

| 角色 | 功能 |
| ---- | ---- |
| 教师 | 题库管理（增删改查、批量导入）、试卷管理（创建 / 随机组卷 / 发布 / 详情，可设考试次数与乱序）、成绩统计（平均分、及格率、分数段分布、单题正确率、导出 CSV）、考试记录与补考名单、学生密码重置 |
| 学生 | 查看可考试卷、参加考试（答题卡 / 跳题 / 交卷二次确认、超时自动收卷）、查看个人成绩与逐题判分结果、错题本、修改密码 |

## 二、技术要点

- **面向对象**：题目继承体系（`Question` 抽象类 → 单选 / 多选 / 判断题）、简单工厂（`QuestionFactory`）、策略模式判分（`service.grading` 包）、工厂模式 DAO（`DaoFactory`）。
- **集合**：`Set` 校验组卷不重复、`Map` 缓存题目与成绩分布、`List` 维护题序。
- **异常处理**：业务异常 `BizException` + 全局异常处理器 `GlobalExceptionHandler`，系统异常记录 `error.log` 不中断运行。
- **多线程**：判分使用固定线程池并行执行（`Executors` + `Future`）；考试超时使用调度线程池自动收卷（`ScheduledExecutorService`）；成绩写库使用 `synchronized` 保护。
- **数据库**：6 张表（user / question / exam_paper / paper_question / exam_session / answer_record），主外键与索引齐全，`utf8mb4` 字符集，组卷与交卷使用事务。
- **代码规范**：四层架构（console / service / dao / entity + common），DAO 泛型化（`BaseDao` + `RowMapper`），JDBC 全部使用 try-with-resources。
- **V2 扩展**：题目解析与错题本、题目批量导入（IO 流 + 逐行校验）、答题卡 / 跳题 / 交卷二次确认、考试次数限制与补考名单（GROUP BY + HAVING 聚合）、单题正确率（聚合统计）、成绩导出 CSV（UTF-8 BOM）、修改/重置密码、题目与选项乱序（每个学生一套置换，作答映射还原）。
- **注册校验（V3）**：`common/InputRules` 统一约束账号格式——用户名与学号只能由数字和字母组成（4-20 位），密码 6-32 位且不能包含汉字；控制台只做提示，拦截点落在 `UserService.register`，改密与教师重置密码复用同一套密码规则。

## 三、环境要求

| 软件 | 版本 | 说明 |
| ---- | ---- | ---- |
| JDK | 1.8+ | 本项目按 JDK 8 编写 |
| MySQL | 8.0 | 服务需运行于本机 3306 端口 |
| Git | 任意 | 课程要求使用 git 版本管理 |

## 四、快速开始

### 1. 初始化数据库（一次性）

```sql
-- 用 MySQL 客户端执行 sql/exam_db.sql（建库、建表、初始数据）
source E:/面向对象的程序设计/OnlineExamSystem/sql/exam_db.sql
```

> 若已存在 V1 版数据库且不想重建，可改用增量脚本（仅补新字段，不清数据）：
> `mysql -uroot -p exam_db < sql/upgrade_v2.sql`

### 2. 准备 JDBC 驱动（一次性）

将驱动 jar 放入 `lib` 目录（本项目按 `lib/mysql-connector-java-8.0.33.jar` 引用）：

```
https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/8.0.33/mysql-connector-j-8.0.33.jar
```

### 3. 配置数据库连接

编辑项目根目录 `db.properties`，按实际环境修改账号密码：

```properties
jdbc.url=jdbc:mysql://localhost:3306/exam_db?useSSL=false&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true
jdbc.user=root
jdbc.password=123456
```

### 4. 编译与运行（Windows）

```bat
:: 编译（输出到 classes 目录）
compile.bat

:: 运行
run.bat
```

或手动执行：

```bat
javac -encoding UTF-8 -cp "lib\mysql-connector-java-8.0.33.jar" -d classes @sources.txt
java -cp "classes;lib\mysql-connector-java-8.0.33.jar;." com.group.exam.Main
```

## 五、默认账号

| 账号 | 密码 | 角色 | 说明              |
| ---- | ---- | ---- |-----------------|
| admin | 123456 | 教师 | 系统管理员           |
| stu001 | 123456 | 学生 | 张三（学号 20260001） |
| stu002 | 123456 | 学生 | 李四（学号 20260002） |
| stu003 | 123456 | 学生 | 王五（学号 20260003） |
| stu004 | 123456 | 学生 | 赵六（学号 20260004） |

> 密码加密方式：`MD5(明文 + group_exam_salt)`，与 `sql/exam_db.sql` 初始数据一致。

## 六、目录结构

```
OnlineExamSystem/
├── sql/
│   ├── exam_db.sql              # 建库建表脚本 + 初始数据（含默认账号与示例题目）
│   └── upgrade_v2.sql           # V2 增量升级脚本（旧库补新字段，不清数据）
├── lib/
│   └── mysql-connector-java-8.0.33.jar   # JDBC 驱动（需单独下载，不入 git）
├── src/com/group/exam/
│   ├── Main.java                # 程序入口
│   ├── common/                  # 常量、数据库工具、密码工具、控制台工具、全局异常
│   ├── entity/                  # 实体 + 题目继承体系 + 工厂
│   ├── dao/                     # JDBC 数据访问层（BaseDao + RowMapper + DaoFactory）
│   ├── service/                 # 业务层：用户、题库、试卷、考试、统计
│   │   └── grading/             # 策略模式判分
│   ├── console/                 # 控制台交互层（教师端 / 学生端 / 考试流程 / 记录）
│   └── test/DevSmokeTest.java   # 开发自检程序（覆盖核心业务与 V2 新功能）
├── questions_import_sample.txt  # 题目批量导入格式示例
├── export/                      # 成绩 CSV 导出目录（运行时自动创建）
├── test-logs/                   # 自动化测试运行记录（自检 / 端到端 / 成绩展示）
├── db.properties                # 数据库连接配置
├── compile.bat / run.bat        # 编译与运行脚本
├── .gitignore
└── README.md
```
