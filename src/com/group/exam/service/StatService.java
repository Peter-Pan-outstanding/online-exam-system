package com.group.exam.service;

import com.group.exam.common.BizException;
import com.group.exam.dao.DaoFactory;
import com.group.exam.dao.AnswerRecordDao;
import com.group.exam.dao.ExamSessionDao;
import com.group.exam.entity.AnswerRecord;
import com.group.exam.entity.ExamPaper;
import com.group.exam.entity.ExamSession;
import com.group.exam.entity.QuestionStat;
import com.group.exam.entity.RetakeStudent;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 成绩统计服务：学生个人成绩、教师班级统计、单题正确率、错题本与成绩导出。
 */
public class StatService {

    private final ExamSessionDao sessionDao = DaoFactory.examSessionDao();
    private final AnswerRecordDao answerRecordDao = DaoFactory.answerRecordDao();

    /**
     * 某学生全部考试记录。
     */
    public List<ExamSession> myScores(int studentId) {
        try {
            return sessionDao.findByStudentId(studentId);
        } catch (SQLException e) {
            throw new BizException("查询成绩失败：" + e.getMessage(), e);
        }
    }

    /**
     * 全部已结束考试记录。
     */
    public List<ExamSession> allFinished() {
        try {
            return sessionDao.findAllFinished();
        } catch (SQLException e) {
            throw new BizException("查询成绩失败：" + e.getMessage(), e);
        }
    }

    /**
     * 已结束考试记录；paperId 为空表示全部试卷。
     */
    public List<ExamSession> examRecords(Integer paperId) {
        try {
            return sessionDao.findAllFinished(paperId);
        } catch (SQLException e) {
            throw new BizException("查询考试记录失败：" + e.getMessage(), e);
        }
    }

    /**
     * 学生错题本：答错过题目的去重列表（同一题多次答错只保留最近一次）。
     */
    public List<AnswerRecord> wrongQuestions(int studentId) {
        try {
            List<AnswerRecord> all = answerRecordDao.findWrongByStudent(studentId);
            Map<Integer, AnswerRecord> latest = new LinkedHashMap<Integer, AnswerRecord>();
            for (AnswerRecord r : all) {
                latest.put(r.getQuestionId(), r);
            }
            return new ArrayList<AnswerRecord>(latest.values());
        } catch (SQLException e) {
            throw new BizException("查询错题本失败：" + e.getMessage(), e);
        }
    }

    /**
     * 补考名单：某试卷上从未及格的学生，带出剩余可考次数。
     */
    public List<RetakeStudent> retakeList(int paperId) {
        try {
            ExamPaper paper = DaoFactory.paperDao().findById(paperId);
            if (paper == null) {
                throw new BizException("试卷不存在");
            }
            List<RetakeStudent> list = sessionDao.findRetakeList(paperId);
            for (RetakeStudent r : list) {
                r.setRemaining(Math.max(0, paper.getMaxAttempts() - r.getAttempts()));
            }
            return list;
        } catch (SQLException e) {
            throw new BizException("查询补考名单失败：" + e.getMessage(), e);
        }
    }

    /**
     * 单题正确率统计：某试卷每道题的作答人数、答对人数与正确率。
     */
    public List<QuestionStat> questionAccuracy(int paperId) {
        try {
            List<QuestionStat> list = answerRecordDao.questionAccuracy(paperId);
            for (QuestionStat st : list) {
                double rate = st.getAnswerCount() == 0 ? 0
                        : st.getCorrectCount() * 100.0 / st.getAnswerCount();
                st.setAccuracy(round1(rate));
            }
            return list;
        } catch (SQLException e) {
            throw new BizException("统计单题正确率失败：" + e.getMessage(), e);
        }
    }

    /**
     * 导出成绩为 CSV 文件（UTF-8 带 BOM，Excel 可直接打开）。
     *
     * @param paperId  试卷编号，null 表示全部
     * @param filePath 导出路径，null 或空时自动生成到 export 目录
     * @return 实际文件路径
     */
    public String exportScoresCsv(Integer paperId, String filePath) {
        List<ExamSession> list = examRecords(paperId);
        if (list.isEmpty()) {
            throw new BizException("没有可导出的成绩记录");
        }
        if (filePath == null || filePath.trim().isEmpty()) {
            filePath = "export/scores_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".csv";
        }
        try {
            java.io.File dir = new java.io.File("export");
            if (!dir.exists() && !dir.mkdirs()) {
                throw new BizException("无法创建导出目录 export/");
            }
            try (BufferedWriter writer = Files.newBufferedWriter(
                    Paths.get(filePath), StandardCharsets.UTF_8)) {
                writer.write("\uFEFF"); // UTF-8 BOM，防止 Excel 打开中文乱码
                writer.write("会话号,学号,姓名,试卷,得分,是否及格,状态,交卷时间");
                writer.newLine();
                for (ExamSession s : list) {
                    writer.write(csvField(String.valueOf(s.getSessionId())));
                    writer.write(',');
                    writer.write(csvField(s.getStudentNo() == null ? "" : s.getStudentNo()));
                    writer.write(',');
                    writer.write(csvField(s.getStudentName()));
                    writer.write(',');
                    writer.write(csvField(s.getPaperName()));
                    writer.write(',');
                    writer.write(csvField(String.valueOf(s.getTotalScore())));
                    writer.write(',');
                    writer.write(csvField(s.getPassed() == 1 ? "是" : "否"));
                    writer.write(',');
                    writer.write(csvField(s.getStatus()));
                    writer.write(',');
                    writer.write(csvField(s.getSubmitTime() == null ? "" : s.getSubmitTime().substring(0, 19)));
                    writer.newLine();
                }
            }
        } catch (IOException e) {
            throw new BizException("导出成绩失败：" + e.getMessage(), e);
        }
        return filePath;
    }

    /** CSV 字段转义：含逗号、引号、换行时用引号包裹并转义引号 */
    private String csvField(String value) {
        String v = value == null ? "" : value;
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    /**
     * 汇总统计：考试人次、平均分、最高/最低分、及格率、分数段分布。
     */
    public Map<String, Object> summary() {
        List<ExamSession> all = allFinished();
        Map<String, Object> stat = new LinkedHashMap<String, Object>();
        stat.put("count", all.size());
        if (all.isEmpty()) {
            stat.put("avg", 0.0);
            stat.put("max", 0.0);
            stat.put("min", 0.0);
            stat.put("passRate", 0.0);
            stat.put("dist", new LinkedHashMap<String, Integer>());
            return stat;
        }
        double sum = 0;
        double max = 0;
        double min = Double.MAX_VALUE;
        int passCount = 0;
        Map<String, Integer> dist = new LinkedHashMap<String, Integer>();
        dist.put("90-100", 0);
        dist.put("80-89", 0);
        dist.put("70-79", 0);
        dist.put("60-69", 0);
        dist.put("0-59", 0);
        for (ExamSession s : all) {
            double score = s.getTotalScore();
            sum += score;
            if (score > max) {
                max = score;
            }
            if (score < min) {
                min = score;
            }
            if (s.getPassed() == 1) {
                passCount++;
            }
            if (score >= 90) {
                dist.put("90-100", dist.get("90-100") + 1);
            } else if (score >= 80) {
                dist.put("80-89", dist.get("80-89") + 1);
            } else if (score >= 70) {
                dist.put("70-79", dist.get("70-79") + 1);
            } else if (score >= 60) {
                dist.put("60-69", dist.get("60-69") + 1);
            } else {
                dist.put("0-59", dist.get("0-59") + 1);
            }
        }
        stat.put("avg", round1(sum / all.size()));
        stat.put("max", round1(max));
        stat.put("min", round1(min));
        stat.put("passRate", round1(passCount * 100.0 / all.size()));
        stat.put("dist", dist);
        return stat;
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }
}
