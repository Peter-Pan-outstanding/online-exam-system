# 在线考试系统（Java SE 控制台）

当前提交范围：截至 2026-11-27 的课程阶段，Java SE + MySQL 8.0 + JDBC。

## 已包含

- 六张表的建库脚本和初始数据。
- common / entity / dao / service / console 分层工程结构。
- DBUtil、PasswordUtil、ConsoleKit 与异常处理基础工具。
- BaseDao 泛型查询、RowMapper、集中装配各模块 DAO 的 DaoFactory；参数化 SQL。
- 学生注册、登录验证、教师/学生角色识别；注册不能自行指定教师身份。
- 题目继承体系及 QuestionFactory、考试会话模型和按题型判分。
- 教师端题库增删改查、答案格式校验及引用保护；随机组卷、试卷详情与发布，组卷事务化保存。
- 学生端进入已发布试卷、逐题作答、交卷、自动判分与查询成绩。教师端可查看基础成绩统计。

## 拉取、编译与运行

1. 安装 JDK 8 或更新版本，配置 java、javac 到 PATH，并准备 MySQL 8.0。
2. 克隆本仓库，在项目根目录操作。
3. 在 MySQL 客户端执行 `source /你的路径/sql/exam_db.sql`。脚本会删除并重建 exam_db，请用于课程测试数据库。随后执行 sql/upgrade_v2.sql，一次性增加 V2 规划字段。已有 V1 数据库只执行升级脚本，保留原数据。
4. 修改根目录 db.properties，填写本机数据库用户名和密码。
5. 自行下载 MySQL Connector/J 8.0.33，将驱动放到 lib/mysql-connector-java-8.0.33.jar。编译不依赖驱动，连接数据库时需要。
6. Windows 执行 compile.bat，再执行 run.bat；IDE 中可将 src 标记为源码目录，添加驱动，运行 com.group.exam.Main，工作目录设为项目根目录。

初始账号：admin（教师）、stu001 / stu002（学生），初始密码均为 123456。
密码按课程方案以 MD5(密码 + group_exam_salt) 保存摘要。多选全对才得分，判断题答案约定为 T/F。

## 阶段计划

11 月 3 日：需求分析、分层设计、开发环境与功能边界确定。
11 月 6 日：数据库、DAO 基础设施、登录注册及题目/会话模型设计。
11 月 10 日：题库管理、试卷管理及事务化组卷。
11 月 13 日：在线考试、自动判分、成绩查询，打通 V1 核心流程。


11 月 17 日至 20 日新增题目解析、按学生去重的错题本、UTF-8 文本批量导入及逐行错误汇总，导入格式见 questions_import_sample.txt。
考试中输入 V 查看已答数量与未答题号，J 跳转修改，S 交卷并进行两次确认。
upgrade_v2.sql 同步包含 11 月 17 日规划的 max_attempts / shuffle 数据库字段，11 月 24 日接入对应业务实现。


11 月 24 日新增考试次数限制、题目与选项乱序、补考名单、单题正确率及教师重置学生密码。
试卷创建时可设最大考试次数与乱序开关。作答按界面字母输入，系统还原为原始答案后判分。
考试截止后自动提交已保存答案，未答题记为未作答。会话状态与答题记录在同一事务保存。
教师端可查看考试记录、补考名单与单题正确率，学生密码留空时重置为 123456。

## 11 月 27 日开发自检

DevSmokeTest 包含 24 项断言，覆盖 V1 主流程以及解析、带 BOM 文件导入、导入错误汇总、密码重置、次数限制、单题正确率、错题本、乱序映射和交卷二次确认。
本次运行结果保存在 test-logs/smoke_v2_20261127.txt，中文日志使用 UTF-8。

请在独立测试库中先执行 sql/exam_db.sql 和 sql/upgrade_v2.sql，并将 db.properties 指向该测试库。
自检使用初始化账号 admin、stu001、stu002，运行时暂时重置学生密码，结束后恢复原摘要并清理本次生成的数据。

执行 compile.bat 后，在项目根目录的命令提示符运行以下命令。

```bat
chcp 65001
java -Dfile.encoding=UTF-8 -cp "classes;lib/mysql-connector-java-8.0.33.jar;." com.group.exam.test.DevSmokeTest
```

通过时输出“通过 24 项，失败 0 项”。失败时程序返回非零退出码。
