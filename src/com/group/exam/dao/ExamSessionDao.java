package com.group.exam.dao;

import com.group.exam.common.Constants;
import com.group.exam.entity.ExamSession;
import com.group.exam.entity.RetakeStudent;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * 考试会话数据访问对象。
 */
public class ExamSessionDao extends BaseDao {

    private static final String BASE_COLUMNS =
            "session_id, paper_id, student_id, start_time, end_time, submit_time, status, total_score, passed";

    private static final RowMapper<ExamSession> MAPPER = new RowMapper<ExamSession>() {
        @Override
        public ExamSession map(ResultSet rs) throws SQLException {
            ExamSession s = new ExamSession();
            s.setSessionId(rs.getInt("session_id"));
            s.setPaperId(rs.getInt("paper_id"));
            s.setStudentId(rs.getInt("student_id"));
            s.setStartTime(rs.getString("start_time"));
            s.setEndTime(rs.getString("end_time"));
            s.setSubmitTime(rs.getString("submit_time"));
            s.setStatus(rs.getString("status"));
            s.setTotalScore(rs.getDouble("total_score"));
            s.setPassed(rs.getInt("passed"));
            s.setStudentName(rs.getString("student_name"));
            s.setStudentNo(rs.getString("student_no"));
            s.setPaperName(rs.getString("paper_name"));
            return s;
        }
    };

    /**
     * 新增考试会话，返回自增主键。
     */
    public int insert(ExamSession session) throws SQLException {
        return insertReturnKey(
                "INSERT INTO exam_session (paper_id, student_id, start_time, end_time, status) "
                        + "VALUES (?, ?, ?, ?, ?)",
                session.getPaperId(), session.getStudentId(),
                session.getStartTime(), session.getEndTime(), session.getStatus());
    }

    public ExamSession findById(int sessionId) throws SQLException {
        return queryOne(
                "SELECT s." + BASE_COLUMNS.replaceAll(", ", ", s.") + ", u.real_name AS student_name, "
                        + "u.student_no AS student_no, p.paper_name AS paper_name "
                        + "FROM exam_session s "
                        + "JOIN user u ON s.student_id = u.user_id "
                        + "JOIN exam_paper p ON s.paper_id = p.paper_id "
                        + "WHERE s.session_id = ?",
                MAPPER, sessionId);
    }

    /**
     * 查询某学生某试卷尚未完成的会话。
     */
    public ExamSession findActiveByStudentAndPaper(int studentId, int paperId) throws SQLException {
        return queryOne(
                "SELECT s." + BASE_COLUMNS.replaceAll(", ", ", s.") + ", u.real_name AS student_name, "
                        + "u.student_no AS student_no, p.paper_name AS paper_name "
                        + "FROM exam_session s "
                        + "JOIN user u ON s.student_id = u.user_id "
                        + "JOIN exam_paper p ON s.paper_id = p.paper_id "
                        + "WHERE s.student_id = ? AND s.paper_id = ? AND s.status = ? "
                        + "ORDER BY s.session_id DESC LIMIT 1",
                MAPPER, studentId, paperId, Constants.SESSION_IN_PROGRESS);
    }

    /**
     * 查询某学生全部考试记录（联表带出姓名、学号与试卷名，供学生成绩列表展示）。
     */
    public List<ExamSession> findByStudentId(int studentId) throws SQLException {
        return queryList(
                "SELECT s." + BASE_COLUMNS.replaceAll(", ", ", s.") + ", u.real_name AS student_name, "
                        + "u.student_no AS student_no, p.paper_name AS paper_name "
                        + "FROM exam_session s "
                        + "JOIN user u ON s.student_id = u.user_id "
                        + "JOIN exam_paper p ON s.paper_id = p.paper_id "
                        + "WHERE s.student_id = ? ORDER BY s.start_time DESC",
                MAPPER, studentId);
    }

    /**
     * 查询所有已结束的考试记录（联表带出姓名、学号与试卷名，供教师成绩统计展示）。
     */
    public List<ExamSession> findAllFinished() throws SQLException {
        return findAllFinished(null);
    }

    /**
     * 查询已结束的考试记录；paperId 为空表示全部试卷。
     */
    public List<ExamSession> findAllFinished(Integer paperId) throws SQLException {
        String sql = "SELECT s." + BASE_COLUMNS.replaceAll(", ", ", s.") + ", u.real_name AS student_name, "
                + "u.student_no AS student_no, p.paper_name AS paper_name "
                + "FROM exam_session s "
                + "JOIN user u ON s.student_id = u.user_id "
                + "JOIN exam_paper p ON s.paper_id = p.paper_id "
                + "WHERE s.status IN ('SUBMITTED', 'TIMEOUT')";
        if (paperId != null) {
            sql += " AND s.paper_id = ?";
            return queryList(sql + " ORDER BY s.submit_time DESC", MAPPER, paperId);
        }
        return queryList(sql + " ORDER BY s.submit_time DESC", MAPPER);
    }

    /**
     * 统计某学生某试卷已结束的考试次数（用于重考次数限制）。
     */
    public int countFinishedByStudentAndPaper(int studentId, int paperId) throws SQLException {
        return queryOne(
                "SELECT COUNT(*) AS c FROM exam_session "
                        + "WHERE student_id = ? AND paper_id = ? AND status IN ('SUBMITTED', 'TIMEOUT')",
                new RowMapper<Integer>() {
                    @Override
                    public Integer map(ResultSet rs) throws SQLException {
                        return rs.getInt("c");
                    }
                }, studentId, paperId);
    }

    /**
     * 补考名单：某试卷上从未及格的学生及其考试次数（按考试次数降序）。
     */
    public List<RetakeStudent> findRetakeList(int paperId) throws SQLException {
        return queryList(
                "SELECT s.student_id AS student_id, u.real_name AS real_name, u.student_no AS student_no, "
                        + "COUNT(*) AS attempts, SUM(s.passed) AS pass_count "
                        + "FROM exam_session s "
                        + "JOIN user u ON s.student_id = u.user_id "
                        + "WHERE s.paper_id = ? AND s.status IN ('SUBMITTED', 'TIMEOUT') "
                        + "GROUP BY s.student_id, u.real_name, u.student_no "
                        + "HAVING SUM(s.passed) = 0 "
                        + "ORDER BY attempts DESC",
                new RowMapper<RetakeStudent>() {
                    @Override
                    public RetakeStudent map(ResultSet rs) throws SQLException {
                        RetakeStudent r = new RetakeStudent();
                        r.setStudentId(rs.getInt("student_id"));
                        r.setRealName(rs.getString("real_name"));
                        r.setStudentNo(rs.getString("student_no"));
                        r.setAttempts(rs.getInt("attempts"));
                        r.setPassCount(rs.getInt("pass_count"));
                        return r;
                    }
                }, paperId);
    }

    /**
     * 交卷后更新成绩与状态。
     */
    public int updateSubmitResult(int sessionId, String status, double totalScore, int passed, String submitTime)
            throws SQLException {
        return update(
                "UPDATE exam_session SET status = ?, total_score = ?, passed = ?, submit_time = ? "
                        + "WHERE session_id = ?",
                status, totalScore, passed, submitTime, sessionId);
    }
}
