package com.group.exam.dao;

import com.group.exam.entity.AnswerRecord;
import com.group.exam.entity.QuestionStat;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 答题明细数据访问对象。
 */
public class AnswerRecordDao extends BaseDao {

    private static final String BASE_COLUMNS =
            "record_id, session_id, question_id, user_answer, is_correct, score";

    private static final RowMapper<AnswerRecord> MAPPER = new RowMapper<AnswerRecord>() {
        @Override
        public AnswerRecord map(ResultSet rs) throws SQLException {
            AnswerRecord r = new AnswerRecord();
            r.setRecordId(rs.getInt("record_id"));
            r.setSessionId(rs.getInt("session_id"));
            r.setQuestionId(rs.getInt("question_id"));
            r.setUserAnswer(rs.getString("user_answer"));
            r.setCorrect(rs.getInt("is_correct"));
            r.setScore(rs.getDouble("score"));
            r.setQuestionContent(rs.getString("question_content"));
            r.setCorrectAnswer(rs.getString("correct_answer"));
            r.setAnalysis(rs.getString("analysis"));
            return r;
        }
    };

    /**
     * 批量插入答题明细。
     */
    public int[] batchInsert(List<AnswerRecord> records) throws SQLException {
        List<Object[]> params = new ArrayList<Object[]>();
        for (AnswerRecord r : records) {
            params.add(new Object[]{
                    r.getSessionId(), r.getQuestionId(), r.getUserAnswer(),
                    r.getCorrect(), r.getScore()
            });
        }
        return batchUpdate(
                "INSERT INTO answer_record (session_id, question_id, user_answer, is_correct, score) "
                        + "VALUES (?, ?, ?, ?, ?)",
                params);
    }

    /**
     * 查询某次考试的全部答题明细（联表带出题干、正确答案与解析，供成绩单展示）。
     */
    public List<AnswerRecord> findBySessionId(int sessionId) throws SQLException {
        return queryList(
                "SELECT r." + BASE_COLUMNS.replaceAll(", ", ", r.") + ", q.content AS question_content, "
                        + "q.correct_answer AS correct_answer, q.analysis AS analysis "
                        + "FROM answer_record r "
                        + "JOIN question q ON r.question_id = q.question_id "
                        + "WHERE r.session_id = ? ORDER BY r.record_id",
                MAPPER, sessionId);
    }

    /**
     * 查询某学生全部答错过的题目记录（联表带出题干、正确答案与解析，供错题本展示）。
     */
    public List<AnswerRecord> findWrongByStudent(int studentId) throws SQLException {
        return queryList(
                "SELECT r." + BASE_COLUMNS.replaceAll(", ", ", r.") + ", q.content AS question_content, "
                        + "q.correct_answer AS correct_answer, q.analysis AS analysis "
                        + "FROM answer_record r "
                        + "JOIN exam_session s ON r.session_id = s.session_id "
                        + "JOIN question q ON r.question_id = q.question_id "
                        + "WHERE s.student_id = ? AND r.is_correct = 0 "
                        + "ORDER BY r.question_id, r.record_id",
                MAPPER, studentId);
    }

    /**
     * 单题正确率统计：某试卷每道题的作答人数、答对人数与正确率。
     */
    public List<QuestionStat> questionAccuracy(int paperId) throws SQLException {
        return queryList(
                "SELECT r.question_id AS question_id, q.content AS content, q.correct_answer AS correct_answer, "
                        + "COUNT(*) AS answer_count, SUM(r.is_correct) AS correct_count "
                        + "FROM answer_record r "
                        + "JOIN exam_session s ON r.session_id = s.session_id "
                        + "JOIN question q ON r.question_id = q.question_id "
                        + "WHERE s.paper_id = ? AND s.status IN ('SUBMITTED', 'TIMEOUT') "
                        + "GROUP BY r.question_id, q.content, q.correct_answer "
                        + "ORDER BY r.question_id",
                new RowMapper<QuestionStat>() {
                    @Override
                    public QuestionStat map(ResultSet rs) throws SQLException {
                        QuestionStat st = new QuestionStat();
                        st.setQuestionId(rs.getInt("question_id"));
                        st.setContent(rs.getString("content"));
                        st.setCorrectAnswer(rs.getString("correct_answer"));
                        st.setAnswerCount(rs.getInt("answer_count"));
                        st.setCorrectCount(rs.getInt("correct_count"));
                        return st;
                    }
                }, paperId);
    }
}
