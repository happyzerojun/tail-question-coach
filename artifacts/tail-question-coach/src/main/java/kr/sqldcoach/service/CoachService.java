package kr.sqldcoach.service;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import kr.sqldcoach.coach.CoachAi;
import kr.sqldcoach.coach.GeneratedQuestion;
import kr.sqldcoach.coach.GradeResult;
import kr.sqldcoach.coach.Transcript;
import kr.sqldcoach.domain.Attempt;
import kr.sqldcoach.domain.AttemptStatus;
import kr.sqldcoach.domain.Question;
import kr.sqldcoach.domain.QuestionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 출제와 채점의 순서를 정한다. 이 클래스에는 @Transactional이 없다.
 *
 * 한 번의 작업은 항상 세 구간으로 나뉜다.
 *   1) 짧은 트랜잭션: 상태를 '진행 중'으로 바꾸고 커밋한다(선점).
 *   2) 트랜잭션 없음: Claude를 호출한다. 이 동안 DB 커넥션과 락을 잡지 않는다.
 *   3) 짧은 트랜잭션: 결과를 저장하거나 실패를 기록한다.
 * 1)에서 선점에 성공한 요청만 2)로 넘어가므로 같은 요청이 겹쳐도 Claude 호출과 저장은 한 번이다.
 */
@Service
public class CoachService {

    private static final Logger log = LoggerFactory.getLogger(CoachService.class);
    private static final String AI_ERROR = "AI 응답을 받지 못했습니다. 잠시 후 다시 시도해 주세요.";
    private static final int MAX_TEXT = 4000;

    private final StudyService study;
    private final CoachAi ai;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public CoachService(StudyService study, CoachAi ai) {
        this.study = study;
        this.ai = ai;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    // ---------- 출제 ----------

    public Long requestQuestion(Long topicId, QuestionType type, String requestKey) {
        if (requestKey == null || requestKey.isBlank() || requestKey.length() > 64) {
            throw new IllegalArgumentException("요청 정보가 올바르지 않습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.");
        }
        StudyService.NewQuestion question;
        try {
            question = study.createQuestion(topicId, type, requestKey);
        } catch (DataIntegrityViolationException e) {
            // 같은 키의 요청이 동시에 들어와 다른 쪽이 먼저 만들었다.
            return study.findQuestionIdByRequestKey(requestKey).orElseThrow(() -> e);
        }
        if (question.created()) {
            executor.execute(() -> generate(question.id()));
        }
        return question.id();
    }

    public void retryQuestion(Long questionId) {
        if (study.claimGenerationRetry(questionId)) {
            executor.execute(() -> generate(questionId));
        }
    }

    private void generate(Long questionId) {
        try {
            StudyService.GenerationInput input = study.loadGenerationInput(questionId);
            GeneratedQuestion generated = ai.generateQuestion(input.subjectName(), input.topicName(),
                    input.topicDescription(), input.type(), input.recentStems());
            study.saveGenerated(questionId, generated);
        } catch (Exception e) {
            log.error("문제 출제 실패 (question={})", questionId, e);
            study.failGeneration(questionId, AI_ERROR);
        }
    }

    // ---------- 답변과 채점 ----------

    /** 답변을 접수한다. 이미 접수된 답변이면 아무것도 하지 않는다. 문제 id를 돌려준다. */
    public Long submitAnswer(Long attemptId, String rawAnswer, String rawReason) {
        Attempt attempt = study.getAttempt(attemptId);
        Question question = attempt.getQuestion();
        if (attempt.getStatus() != AttemptStatus.AWAITING) {
            return question.getId();
        }

        String answer = rawAnswer == null ? "" : rawAnswer.strip();
        String reason = rawReason == null ? "" : rawReason.strip();
        if (answer.length() > MAX_TEXT || reason.length() > MAX_TEXT) {
            throw new IllegalArgumentException("답변이 너무 깁니다. " + MAX_TEXT + "자 이내로 적어 주세요.");
        }
        if (attempt.getStep() == 0) {
            if (question.isMultipleChoice() && !answer.matches("[1-4]")) {
                throw new IllegalArgumentException("보기 중 하나를 골라 주세요.");
            }
            if (answer.isEmpty()) {
                throw new IllegalArgumentException("예상 결과를 적어 주세요.");
            }
            if (reason.isEmpty()) {
                throw new IllegalArgumentException("그렇게 답한 이유를 적어 주세요.");
            }
        } else if (answer.isEmpty()) {
            throw new IllegalArgumentException("답변을 적어 주세요.");
        }

        if (study.claimSubmit(attemptId, answer, attempt.getStep() == 0 ? reason : null)) {
            executor.execute(() -> grade(attemptId));
        }
        return question.getId();
    }

    public Long retryGrading(Long attemptId) {
        Attempt attempt = study.getAttempt(attemptId);
        if (study.claimGradingRetry(attemptId)) {
            executor.execute(() -> grade(attemptId));
        }
        return attempt.getQuestion().getId();
    }

    private void grade(Long attemptId) {
        try {
            Transcript transcript = study.loadTranscript(attemptId);
            GradeResult result = ai.grade(transcript, knownCorrect(attemptId));
            study.saveGrading(attemptId, result);
        } catch (Exception e) {
            log.error("채점 실패 (attempt={})", attemptId, e);
            study.failGrading(attemptId, AI_ERROR);
        }
    }

    /** 4지선다의 첫 답은 번호 비교로 정답 여부가 정해진다. 그 밖에는 Claude가 판단한다. */
    private Boolean knownCorrect(Long attemptId) {
        Attempt attempt = study.getAttempt(attemptId);
        Question question = attempt.getQuestion();
        if (attempt.getStep() == 0 && question.isMultipleChoice()) {
            return question.getCorrectAnswer().equals(attempt.getAnswer());
        }
        return null;
    }
}
