package kr.sqldcoach.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import kr.sqldcoach.coach.GeneratedQuestion;
import kr.sqldcoach.coach.GradeResult;
import kr.sqldcoach.coach.Transcript;
import kr.sqldcoach.domain.Attempt;
import kr.sqldcoach.domain.Evidence;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.Question;
import kr.sqldcoach.domain.QuestionStatus;
import kr.sqldcoach.domain.QuestionType;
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

/**
 * 풀이 상태를 바꾸는 DB 작업. 메서드 하나가 짧은 트랜잭션 하나다.
 * 이 클래스는 Claude를 호출하지 않는다. 호출 순서는 {@link CoachService}가 정한다.
 */
@Service
public class StudyService {

    private final TopicRepository topics;
    private final QuestionRepository questions;
    private final AttemptRepository attempts;
    private final ReviewScheduleRepository schedules;
    private final Clock clock;
    private final Duration staleAfter;

    public StudyService(TopicRepository topics, QuestionRepository questions, AttemptRepository attempts,
                        ReviewScheduleRepository schedules, Clock clock,
                        @Value("${coach.stale-seconds}") long staleSeconds) {
        this.topics = topics;
        this.questions = questions;
        this.attempts = attempts;
        this.schedules = schedules;
        this.clock = clock;
        this.staleAfter = Duration.ofSeconds(staleSeconds);
    }

    public record NewQuestion(Long id, boolean created) {
    }

    public record GenerationInput(Exam exam, String subjectName, String topicName, String topicDescription,
                                  QuestionType type, List<String> recentStems) {
    }

    // ---------- 출제 ----------

    /**
     * '출제 중' 상태의 문제 행을 만든다. 같은 requestKey로 이미 만든 문제가 있으면 그 문제를 돌려준다.
     * 동시에 두 요청이 들어오면 한쪽은 유니크 제약 위반으로 실패하며, 호출한 쪽에서 다시 조회한다.
     */
    @Transactional
    public NewQuestion createQuestion(Long topicId, QuestionType requestedType, String requestKey) {
        Optional<Question> existing = questions.findByRequestKey(requestKey);
        if (existing.isPresent()) {
            return new NewQuestion(existing.get().getId(), false);
        }
        Topic topic = topics.findById(topicId).orElseThrow(() -> new NoSuchElementException("주제를 찾을 수 없습니다."));
        QuestionType type = chooseType(topic, requestedType);
        Question question = questions.saveAndFlush(new Question(topic, type, requestKey, clock.instant()));
        return new NewQuestion(question.getId(), true);
    }

    @Transactional(readOnly = true)
    public Optional<Long> findQuestionIdByRequestKey(String requestKey) {
        return questions.findByRequestKey(requestKey).map(Question::getId);
    }

    /**
     * 필기와 SQLD 1과목은 4지선다, 실기는 주관식이다.
     * SQLD 2과목만 4지선다와 SQL 결과 예측 중에 고를 수 있고, 고르지 않으면 반반으로 섞는다.
     */
    private static QuestionType chooseType(Topic topic, QuestionType requested) {
        if (!topic.isTypeChoice()) {
            return topic.getFixedType();
        }
        if (requested == QuestionType.MULTIPLE_CHOICE || requested == QuestionType.SQL_RESULT) {
            return requested;
        }
        return ThreadLocalRandom.current().nextBoolean() ? QuestionType.MULTIPLE_CHOICE : QuestionType.SQL_RESULT;
    }

    @Transactional(readOnly = true)
    public GenerationInput loadGenerationInput(Long questionId) {
        Question question = questions.findById(questionId).orElseThrow();
        Topic topic = question.getTopic();
        List<String> recentStems = questions
                .findTop8ByTopicIdAndStatusOrderByIdDesc(topic.getId(), QuestionStatus.READY)
                .stream().map(Question::getStem).toList();
        return new GenerationInput(topic.getExam(), topic.getSubjectName(), topic.getName(), topic.getDescription(),
                question.getType(), recentStems);
    }

    /** 출제 결과를 저장하고 첫 답변 칸(step 0)을 연다. 이미 처리된 문제면 아무것도 하지 않는다. */
    @Transactional
    public void saveGenerated(Long questionId, GeneratedQuestion generated, List<Evidence> evidence) {
        Question question = questions.findByIdForUpdate(questionId).orElseThrow();
        if (question.getStatus() != QuestionStatus.GENERATING) {
            return;
        }
        question.fill(generated.stem(), generated.code(), generated.choices(), generated.answer(),
                generated.explanation(), generated.keyConcept(), evidence);
        attempts.save(new Attempt(question, 1, 0, null, clock.instant()));
    }

    @Transactional
    public void failGeneration(Long questionId, String message) {
        questions.markFailed(questionId, message);
    }

    @Transactional
    public boolean claimGenerationRetry(Long questionId) {
        Instant now = clock.instant();
        return questions.claimRetry(questionId, now, now.minus(staleAfter)) == 1;
    }

    // ---------- 답변과 채점 ----------

    @Transactional(readOnly = true)
    public Attempt getAttempt(Long attemptId) {
        return attempts.findById(attemptId).orElseThrow(() -> new NoSuchElementException("답변을 찾을 수 없습니다."));
    }

    /** 답을 저장하고 '채점 중'으로 바꾼다. 이 요청이 채점을 맡게 됐을 때만 true. */
    @Transactional
    public boolean claimSubmit(Long attemptId, String answer, String reason) {
        return attempts.claimSubmit(attemptId, answer, reason, clock.instant()) == 1;
    }

    @Transactional
    public boolean claimGradingRetry(Long attemptId) {
        Instant now = clock.instant();
        return attempts.claimRetry(attemptId, now, now.minus(staleAfter)) == 1;
    }

    /** Claude에게 보낼 내용을 값으로 복사해 둔다. 트랜잭션은 여기서 끝난다. */
    @Transactional(readOnly = true)
    public Transcript loadTranscript(Long attemptId) {
        Attempt current = attempts.findById(attemptId).orElseThrow();
        Question question = current.getQuestion();
        List<Transcript.Turn> previous = attempts
                .findByQuestionIdAndRoundNoOrderByStepAsc(question.getId(), current.getRoundNo())
                .stream()
                .filter(a -> a.getStep() < current.getStep())
                .map(StudyService::toTurn)
                .toList();
        return new Transcript(question.getTopic().getExam(), question.getType().getLabel(),
                question.getTopic().getName(), question.isMultipleChoice(), question.getStem(),
                question.getCode(), question.getChoices(), question.getCorrectAnswerText(),
                question.getExplanation(), previous, toTurn(current));
    }

    private static Transcript.Turn toTurn(Attempt a) {
        return new Transcript.Turn(a.getStep(), a.getPrompt(), a.getAnswerText(), a.getReason(), a.getCorrect());
    }

    /**
     * 채점 결과를 저장한다. 꼬리질문이 있으면 다음 답변 칸을 열고, 없으면 풀이를 끝내고 복습 일정을 갱신한다.
     * '채점 중'이 아닌 답변이면 아무것도 하지 않으므로 결과가 두 번 저장되지 않는다.
     */
    @Transactional
    public void saveGrading(Long attemptId, GradeResult result, List<Evidence> evidence) {
        Attempt attempt = attempts.findByIdForUpdate(attemptId).orElseThrow();
        if (attempt.getStatus() != kr.sqldcoach.domain.AttemptStatus.GRADING) {
            return;
        }
        Instant now = clock.instant();
        attempt.grade(result.correct(), result.feedback(), result.flaws(), evidence, now);
        if (result.hasFollowUp()) {
            attempts.save(new Attempt(attempt.getQuestion(), attempt.getRoundNo(), attempt.getStep() + 1,
                    result.followUpQuestion(), now));
            return;
        }
        attempt.finish(result.summary(), result.weakPoints());
        updateReviewSchedule(attempt, now);
    }

    @Transactional
    public void failGrading(Long attemptId, String message) {
        attempts.markFailed(attemptId, message);
    }

    /**
     * 간격 반복 규칙.
     * - 문제나 꼬리질문을 하나라도 틀리면 1일 뒤 복습(1단계)부터 다시 시작한다.
     * - 복습에서 모두 맞히면 다음 단계(3일 뒤, 7일 뒤)로 넘어가고, 7일 복습까지 통과하면 일정이 끝난다.
     */
    private void updateReviewSchedule(Attempt finalAttempt, Instant now) {
        Question question = finalAttempt.getQuestion();
        boolean allCorrect = attempts
                .findByQuestionIdAndRoundNoOrderByStepAsc(question.getId(), finalAttempt.getRoundNo())
                .stream().noneMatch(Attempt::isWrong);

        int passedStage = 0;
        for (ReviewSchedule pending : schedules.findByQuestionIdAndStatus(question.getId(), ReviewStatus.PENDING)) {
            pending.complete(allCorrect, now);
            passedStage = Math.max(passedStage, pending.getStage());
        }

        LocalDate today = LocalDate.now(clock);
        if (!allCorrect) {
            schedules.save(new ReviewSchedule(question, 1, today, now));
        } else if (passedStage > 0 && passedStage < ReviewSchedule.LAST_STAGE) {
            schedules.save(new ReviewSchedule(question, passedStage + 1, today, now));
        }
    }

    // ---------- 복습 ----------

    /** 같은 문제의 새 회차를 연다. 끝나지 않은 회차가 있으면 새로 만들지 않고 그 회차를 이어 간다. */
    @Transactional
    public void startReviewRound(Long questionId) {
        Question question = questions.findByIdForUpdate(questionId)
                .orElseThrow(() -> new NoSuchElementException("문제를 찾을 수 없습니다."));
        List<Attempt> all = attempts.findByQuestionIdOrderByRoundNoAscStepAsc(questionId);
        if (question.getStatus() != QuestionStatus.READY || all.isEmpty()) {
            return;
        }
        Attempt last = all.get(all.size() - 1);
        if (!(last.isGraded() && last.isFinalStep())) {
            return;
        }
        attempts.save(new Attempt(question, last.getRoundNo() + 1, 0, null, clock.instant()));
    }
}
