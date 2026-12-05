package kr.sqldcoach.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import kr.sqldcoach.domain.Attempt;
import kr.sqldcoach.domain.AttemptStatus;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.Question;
import kr.sqldcoach.domain.QuestionStatus;
import kr.sqldcoach.domain.ReviewSchedule;
import kr.sqldcoach.domain.ReviewStatus;
import kr.sqldcoach.domain.Topic;
import kr.sqldcoach.repo.AttemptRepository;
import kr.sqldcoach.repo.QuestionRepository;
import kr.sqldcoach.repo.ReviewScheduleRepository;
import kr.sqldcoach.repo.TopicRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 화면에 필요한 데이터를 읽기 전용 트랜잭션에서 모아 준다. */
@Service
@Transactional(readOnly = true)
public class ViewService {

    private final TopicRepository topics;
    private final QuestionRepository questions;
    private final AttemptRepository attempts;
    private final ReviewScheduleRepository schedules;
    private final Clock clock;
    private final Duration staleAfter;

    public ViewService(TopicRepository topics, QuestionRepository questions, AttemptRepository attempts,
                       ReviewScheduleRepository schedules, Clock clock,
                       @Value("${coach.stale-seconds}") long staleSeconds) {
        this.topics = topics;
        this.questions = questions;
        this.attempts = attempts;
        this.schedules = schedules;
        this.clock = clock;
        this.staleAfter = Duration.ofSeconds(staleSeconds);
    }

    /** 주제 하나의 풀이 통계 */
    public record TopicStat(Topic topic, long solved, long mainCorrect, long followTotal, long followCorrect) {

        /** 문제 정답률(%). 푼 문제가 없으면 null */
        public Integer accuracy() {
            return solved == 0 ? null : (int) Math.round(mainCorrect * 100.0 / solved);
        }

        /** 꼬리질문 통과율(%). 답한 꼬리질문이 없으면 null */
        public Integer followAccuracy() {
            return followTotal == 0 ? null : (int) Math.round(followCorrect * 100.0 / followTotal);
        }

        public String level() {
            Integer value = accuracy();
            if (value == null) {
                return "none";
            }
            return value >= 80 ? "good" : value >= 50 ? "mid" : "weak";
        }
    }

    public record SubjectGroup(int subject, String name, List<TopicStat> topics) {
    }

    public List<TopicStat> topicStats(Exam exam) {
        Map<Long, long[]> counts = new LinkedHashMap<>();
        for (AttemptRepository.GradedCount row : attempts.countGradedByTopic()) {
            long[] c = counts.computeIfAbsent(row.getTopicId(), id -> new long[4]);
            boolean correct = Boolean.TRUE.equals(row.getCorrect());
            if (row.getStep() == 0) {
                c[0] += row.getTotal();
                c[1] += correct ? row.getTotal() : 0;
            } else {
                c[2] += row.getTotal();
                c[3] += correct ? row.getTotal() : 0;
            }
        }
        return topics.findByExamOrderBySubjectAscSortOrderAsc(exam).stream().map(topic -> {
            long[] c = counts.getOrDefault(topic.getId(), new long[4]);
            return new TopicStat(topic, c[0], c[1], c[2], c[3]);
        }).toList();
    }

    public List<SubjectGroup> subjectGroups(Exam exam) {
        Map<Integer, List<TopicStat>> bySubject = topicStats(exam).stream()
                .collect(Collectors.groupingBy(s -> s.topic().getSubject(), LinkedHashMap::new, Collectors.toList()));
        return bySubject.entrySet().stream()
                .map(e -> new SubjectGroup(e.getKey(), e.getValue().get(0).topic().getSubjectName(), e.getValue()))
                .toList();
    }

    public TopicStat topicStat(Long topicId) {
        Topic topic = topics.findById(topicId)
                .orElseThrow(() -> new NoSuchElementException("주제를 찾을 수 없습니다."));
        return topicStats(topic.getExam()).stream().filter(s -> s.topic().getId().equals(topicId)).findFirst()
                .orElseThrow();
    }

    public List<Question> recentQuestions(Long topicId) {
        return questions.findTop5ByTopicIdAndStatusOrderByIdDesc(topicId, QuestionStatus.READY);
    }

    public long dueCount(Exam exam) {
        return schedules.countByStatusAndDueDateLessThanEqualAndQuestionTopicExam(
                ReviewStatus.PENDING, LocalDate.now(clock), exam);
    }

    /** 가장 최근에 손댄 풀이가 아직 끝나지 않았으면 그 문제를 돌려준다. */
    public Question unfinishedQuestion(Exam exam) {
        return attempts.findTopByQuestionTopicExamOrderByIdDesc(exam)
                .filter(a -> !(a.isGraded() && a.isFinalStep()))
                .map(Attempt::getQuestion)
                .orElse(null);
    }

    // ---------- 문제 풀이 화면 ----------

    /**
     * 문제 풀이 화면의 상태.
     * state: GENERATING(출제 중), GEN_FAILED(출제 실패), ANSWER(답 입력), GRADING(채점 중),
     * GRADE_FAILED(채점 실패), DONE(풀이 끝)
     */
    public record QuestionPage(Question question, int roundNo, List<Attempt> attempts, Attempt current,
                               String state, ReviewSchedule nextReview) {

        public boolean waiting() {
            return state.equals("GENERATING") || state.equals("GRADING");
        }

        /** 상태와 현재 답변을 합친 값. 이 값이 달라지면 화면 내용이 바뀐 것이다. */
        public String stateKey() {
            return state + ":" + (current == null ? 0 : current.getId());
        }

        public boolean review() {
            return roundNo > 1;
        }

        /** 첫 답이 채점된 뒤에는 정답을 보여 준다. */
        public boolean answerRevealed() {
            return !attempts.isEmpty() && attempts.get(0).isGraded();
        }

        public List<Attempt> graded() {
            return attempts.stream().filter(Attempt::isGraded).toList();
        }

        public long wrongCount() {
            return attempts.stream().filter(Attempt::isWrong).count();
        }
    }

    public QuestionPage questionPage(Long questionId) {
        Question question = questions.findById(questionId)
                .orElseThrow(() -> new NoSuchElementException("문제를 찾을 수 없습니다."));
        Instant staleBefore = clock.instant().minus(staleAfter);

        if (question.getStatus() != QuestionStatus.READY) {
            boolean failed = question.getStatus() == QuestionStatus.FAILED
                    || question.getGenerationStartedAt().isBefore(staleBefore);
            return new QuestionPage(question, 1, List.of(), null, failed ? "GEN_FAILED" : "GENERATING", null);
        }

        List<Attempt> all = attempts.findByQuestionIdOrderByRoundNoAscStepAsc(questionId);
        int roundNo = all.get(all.size() - 1).getRoundNo();
        List<Attempt> round = all.stream().filter(a -> a.getRoundNo() == roundNo).toList();
        Attempt current = round.get(round.size() - 1);

        String state = switch (current.getStatus()) {
            case AWAITING -> "ANSWER";
            case GRADING -> current.getGradingStartedAt().isBefore(staleBefore) ? "GRADE_FAILED" : "GRADING";
            case FAILED -> "GRADE_FAILED";
            case GRADED -> "DONE";
        };
        ReviewSchedule nextReview = state.equals("DONE")
                ? schedules.findByQuestionIdAndStatus(questionId, ReviewStatus.PENDING).stream().findFirst().orElse(null)
                : null;
        return new QuestionPage(question, roundNo, round, current, state, nextReview);
    }

    // ---------- 오답노트 ----------

    public record NoteRow(Question question, int rounds, long wrongCount, boolean lastRoundClean,
                          ReviewSchedule nextReview) {
    }

    public List<NoteRow> wrongNotes(Exam exam, Long topicId) {
        List<Question> wrong = questions.findWrongNotes(exam, topicId);
        if (wrong.isEmpty()) {
            return List.of();
        }
        List<Long> ids = wrong.stream().map(Question::getId).toList();
        Map<Long, List<Attempt>> attemptsByQuestion = attempts.findByQuestionIdInOrderByRoundNoAscStepAsc(ids)
                .stream().collect(Collectors.groupingBy(a -> a.getQuestion().getId()));
        Map<Long, ReviewSchedule> pending = schedules.findByQuestionIdInAndStatus(ids, ReviewStatus.PENDING)
                .stream().collect(Collectors.toMap(s -> s.getQuestion().getId(), s -> s, (a, b) -> a));

        List<NoteRow> rows = new ArrayList<>();
        for (Question question : wrong) {
            List<Attempt> list = attemptsByQuestion.getOrDefault(question.getId(), List.of());
            int rounds = list.stream().mapToInt(Attempt::getRoundNo).max().orElse(1);
            long wrongCount = list.stream().filter(Attempt::isWrong).count();
            boolean lastRoundClean = list.stream().filter(a -> a.getRoundNo() == rounds).noneMatch(Attempt::isWrong)
                    && list.stream().anyMatch(a -> a.getRoundNo() == rounds && a.isFinalStep());
            rows.add(new NoteRow(question, rounds, wrongCount, lastRoundClean, pending.get(question.getId())));
        }
        return rows;
    }

    public record RoundView(int roundNo, List<Attempt> attempts) {

        public boolean finished() {
            return attempts.stream().anyMatch(Attempt::isFinalStep);
        }

        public Attempt last() {
            return attempts.get(attempts.size() - 1);
        }

        public long wrongCount() {
            return attempts.stream().filter(Attempt::isWrong).count();
        }
    }

    public record NoteDetail(Question question, List<RoundView> rounds, ReviewSchedule nextReview) {
    }

    public NoteDetail noteDetail(Long questionId) {
        Question question = questions.findById(questionId)
                .filter(q -> q.getStatus() == QuestionStatus.READY)
                .orElseThrow(() -> new NoSuchElementException("문제를 찾을 수 없습니다."));
        Map<Integer, List<Attempt>> byRound = attempts.findByQuestionIdOrderByRoundNoAscStepAsc(questionId).stream()
                .filter(a -> a.getStatus() != AttemptStatus.AWAITING)
                .collect(Collectors.groupingBy(Attempt::getRoundNo, LinkedHashMap::new, Collectors.toList()));
        List<RoundView> rounds = byRound.entrySet().stream()
                .map(e -> new RoundView(e.getKey(), e.getValue())).toList();
        ReviewSchedule nextReview = schedules.findByQuestionIdAndStatus(questionId, ReviewStatus.PENDING)
                .stream().findFirst().orElse(null);
        return new NoteDetail(question, rounds, nextReview);
    }

    // ---------- 복습 ----------

    public List<ReviewSchedule> dueReviews(Exam exam) {
        return schedules.findByStatusAndDueDateLessThanEqualAndQuestionTopicExamOrderByDueDateAscIdAsc(
                ReviewStatus.PENDING, LocalDate.now(clock), exam);
    }

    public List<ReviewSchedule> upcomingReviews(Exam exam) {
        return schedules.findByStatusAndDueDateGreaterThanAndQuestionTopicExamOrderByDueDateAscIdAsc(
                ReviewStatus.PENDING, LocalDate.now(clock), exam);
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }
}
