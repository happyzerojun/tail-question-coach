package kr.sqldcoach.coach;

import java.util.List;
import java.util.Objects;
import kr.sqldcoach.domain.Attempt;
import kr.sqldcoach.domain.Evidence;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.QuestionType;
import org.springframework.stereotype.Component;

/** 출제와 채점 프롬프트를 만들고, Claude의 JSON 응답이 약속한 형식인지 검증한다. */
@Component
public class CoachAi {

    private static final String RULES = """

            규칙:
            - 모든 문장은 자연스러운 한국어 존댓말로 씁니다.
            - 응답은 지시된 형식의 JSON 객체 하나만 출력합니다. 코드펜스, 머리말, 설명을 붙이지 않습니다.
            - JSON 문자열 안의 줄바꿈은 \\n 으로 표기합니다.
            - 마크다운 문법과 이모지를 쓰지 않습니다.
            """;

    private static String system(Exam exam) {
        String role = switch (exam) {
            case SQLD -> """
                    당신은 SQLD(SQL 개발자) 자격시험의 출제위원이자 1:1 학습 코치입니다.
                    한국데이터산업진흥원의 SQLD 출제 범위(1과목 데이터 모델링의 이해, 2과목 SQL 기본 및 활용)와 용어를 따릅니다.
                    SQL 문법과 실행 결과는 Oracle 기준으로 판단합니다.""";
            case ENGINEER_WRITTEN -> """
                    당신은 정보처리기사 필기시험의 출제위원이자 1:1 학습 코치입니다.
                    한국산업인력공단의 정보처리기사 필기 출제 기준(소프트웨어 설계, 소프트웨어 개발, 데이터베이스 구축, 프로그래밍 언어 활용, 정보시스템 구축 관리)과 수험 과정에서 통용되는 용어를 따릅니다.
                    필기시험은 4지선다형입니다.""";
            case ENGINEER_PRACTICAL -> """
                    당신은 정보처리기사 실기시험의 출제위원이자 1:1 학습 코치입니다.
                    실기시험은 보기 없이 답을 직접 쓰는 주관식(코드 실행 결과 작성, SQL 작성, 용어 단답과 약술)입니다.
                    코드는 C, Java, Python의 표준 동작 기준으로, SQL은 표준 SQL 기준으로 판단합니다.""";
        };
        return role + RULES;
    }

    /** 검색해 온 개념 노트 조각을 프롬프트에 붙인다. 번호는 usedNotes로 돌려받는다. */
    private static void appendEvidence(StringBuilder prompt, List<Evidence> evidence, String purpose) {
        if (evidence.isEmpty()) {
            return;
        }
        prompt.append("[참고 개념 노트]\n");
        for (int i = 0; i < evidence.size(); i++) {
            Evidence e = evidence.get(i);
            prompt.append('(').append(i + 1).append(") ").append(e.noteTitle()).append(": ")
                    .append(e.text()).append('\n');
        }
        prompt.append("위 조각은 학습자의 개념 노트에서 검색한 것입니다. 관련이 있는 조각은 그 내용과 용어에 맞춰 ")
                .append(purpose)
                .append("하고, 관련이 없는 조각은 무시하세요. 실제로 근거로 삼은 조각의 번호를 usedNotes에 적습니다.\n\n");
    }

    private final ClaudeClient claude;

    public CoachAi(ClaudeClient claude) {
        this.claude = claude;
    }

    public GeneratedQuestion generateQuestion(Exam exam, String subjectName, String topicName,
                                              String topicDescription, QuestionType type,
                                              List<String> recentStems, List<Evidence> evidence) {
        boolean multipleChoice = type == QuestionType.MULTIPLE_CHOICE;
        StringBuilder prompt = new StringBuilder();
        prompt.append(exam == Exam.ENGINEER_PRACTICAL ? "문제 영역: " : "과목: ").append(subjectName).append('\n');
        prompt.append("주제: ").append(topicName).append(" (").append(topicDescription).append(")\n");
        prompt.append("문제 유형: ").append(type.getLabel()).append("\n\n");

        if (!recentStems.isEmpty()) {
            prompt.append("이 학습자가 이 주제에서 최근에 푼 문제입니다. 다른 논점을 고르세요:\n");
            recentStems.forEach(stem -> prompt.append("- ").append(stem).append('\n'));
            prompt.append('\n');
        }

        appendEvidence(prompt, evidence, "출제");
        prompt.append(exam.getLabel())
                .append(" 기출 스타일의 문제를 1개 출제하세요. 실제 시험 난이도에 맞추고, 헷갈리기 쉬운 지점을 겨냥하세요.\n");
        if (multipleChoice) {
            prompt.append("""
                    - 4지선다형입니다. "가장 적절한 것은?" 또는 "가장 적절하지 않은 것은?" 형태로 묻습니다.
                    - 보기는 정확히 4개이고 정답은 정확히 1개입니다. 보기 앞에 번호를 붙이지 않습니다.
                    - 테이블 데이터나 SQL이 필요하면 code에 넣고, 필요 없으면 code는 null로 둡니다.
                    - answer에는 정답 보기의 번호("1"~"4")만 적습니다.
                    """);
        } else if (type == QuestionType.SQL_RESULT) {
            prompt.append("""
                    - SQL 결과 예측형입니다. 작은 테이블(6행 이하)의 데이터와 SQL 1개를 주고 실행 결과를 묻습니다.
                    - code에 테이블 이름, 컬럼, 데이터(텍스트 표)와 SQL을 순서대로 넣습니다.
                    - choices는 빈 배열로 둡니다.
                    - answer에는 기대 결과를 적습니다. 결과가 여러 행이면 줄바꿈으로 구분하고, 행 순서가 보장되지 않으면 그 사실도 적습니다.
                    - NULL 처리, 조인 결과 건수, 정렬, 집계처럼 결과가 갈리는 지점을 넣으세요.
                    """);
        } else {
            prompt.append("""
                    - 주관식입니다. 보기를 주지 않고 답을 직접 쓰게 합니다. choices는 빈 배열로 둡니다.
                    - 문제 영역이 코드 출력 결과 예측이면 code에 25줄 이내의 완전한 프로그램을 넣고 출력 결과를 쓰게 합니다. answer에는 출력 결과를 그대로 적습니다. 포인터와 배열, 재귀, 반복문의 경계, 상속과 오버라이딩, 슬라이싱처럼 결과가 갈리는 지점을 넣으세요.
                    - 문제 영역이 SQL이면 code에 테이블 구조와 데이터를 넣고, 조건에 맞는 SQL을 작성하게 하거나 주어진 SQL의 실행 결과를 쓰게 합니다. answer에는 모범 SQL 또는 기대 결과를 적습니다.
                    - 문제 영역이 용어 단답형이면 설명을 주고 해당 용어를 쓰게 하거나, 용어의 핵심을 한두 문장으로 약술하게 합니다. code는 null로 둡니다. answer에는 용어(한글 표기와 영문 표기)나 모범 약술을 적습니다.
                    """);
        }
        prompt.append("""
                - 코드나 SQL이 있으면 출력하기 전에 한 단계씩 직접 실행해 보고 정답이 맞는지 확인하세요.

                JSON 형식:
                {
                  "stem": "문제 지문",
                  "code": "테이블 데이터와 SQL (없으면 null)",
                  "choices": ["보기1", "보기2", "보기3", "보기4"],
                  "answer": "정답",
                  "explanation": "정답의 근거와 오답이 틀린 이유를 3~6문장으로",
                  "keyConcept": "이 문제의 핵심 개념을 한 구절로",
                  "usedNotes": [근거로 삼은 참고 개념 노트 번호, 없으면 빈 배열]
                }
                """);

        return claude.askJson(system(exam), prompt.toString(), GeneratedQuestion.class,
                generated -> validateQuestion(generated, type));
    }

    private static GeneratedQuestion validateQuestion(GeneratedQuestion q, QuestionType type) {
        if (isBlank(q.stem()) || isBlank(q.answer()) || isBlank(q.explanation())) {
            throw new CoachException("출제 응답에 지문, 정답, 해설 중 빠진 것이 있습니다.");
        }
        String code = isBlank(q.code()) || "null".equals(q.code().trim()) ? null : q.code().strip();
        String keyConcept = isBlank(q.keyConcept()) ? null : truncate(q.keyConcept().trim(), 200);
        if (type == QuestionType.MULTIPLE_CHOICE) {
            List<String> choices = clean(q.choices());
            String answer = q.answer().trim().replaceAll("[^0-9]", "");
            if (choices.size() != 4 || !answer.matches("[1-4]")) {
                throw new CoachException("4지선다 문제의 보기 또는 정답 번호가 올바르지 않습니다.");
            }
            return new GeneratedQuestion(q.stem().trim(), code, choices, answer, q.explanation().trim(), keyConcept,
                    q.usedNotes());
        }
        if (type == QuestionType.SQL_RESULT && code == null) {
            throw new CoachException("SQL 결과 예측 문제에 테이블과 SQL이 없습니다.");
        }
        return new GeneratedQuestion(q.stem().trim(), code, List.of(), q.answer().strip(),
                q.explanation().trim(), keyConcept, q.usedNotes());
    }

    /**
     * 답변 하나를 채점한다.
     *
     * @param knownCorrect 서버가 이미 정답 여부를 아는 경우(4지선다 번호 비교)의 값, 모르면 null
     */
    public GradeResult grade(Transcript t, Boolean knownCorrect, List<Evidence> evidence) {
        int step = t.current().step();
        boolean mustContinue = step == 0;
        boolean mustFinish = step >= Attempt.MAX_FOLLOW_UPS;

        StringBuilder prompt = new StringBuilder();
        prompt.append("주제: ").append(t.topicName()).append('\n');
        prompt.append("문제 유형: ").append(t.typeLabel()).append("\n\n");
        prompt.append("[문제]\n").append(t.stem()).append('\n');
        if (t.code() != null) {
            prompt.append('\n').append(t.code()).append('\n');
        }
        if (t.multipleChoice()) {
            for (int i = 0; i < t.choices().size(); i++) {
                prompt.append(i + 1).append(") ").append(t.choices().get(i)).append('\n');
            }
        }
        prompt.append("\n[정답]\n").append(t.correctAnswer()).append('\n');
        prompt.append("\n[해설]\n").append(t.explanation()).append("\n\n");

        if (!t.previousTurns().isEmpty()) {
            prompt.append("[지금까지의 문답]\n");
            t.previousTurns().forEach(turn -> appendTurn(prompt, turn));
            prompt.append('\n');
        }

        appendEvidence(prompt, evidence, "채점하고 꼬리질문을 작성");
        prompt.append("[채점할 답변]\n");
        appendTurn(prompt, t.current());
        prompt.append('\n');

        if (step == 0) {
            if (knownCorrect != null) {
                prompt.append("고른 번호를 정답과 비교한 결과는 ")
                        .append(knownCorrect ? "정답" : "오답")
                        .append("입니다. correct에는 이 값을 그대로 적으세요.\n");
            } else {
                prompt.append("학습자가 적은 답이 정답과 같은 내용인지 판단해 correct에 적으세요. "
                        + "표기 방식(공백, 구분자, 대소문자)만 다르면 정답입니다. "
                        + "용어는 한글 표기와 영문 표기, 널리 쓰이는 동의어를 모두 인정하고, "
                        + "SQL 작성 문제는 모범 답과 달라도 같은 결과를 내면 정답입니다.\n");
            }
            prompt.append("""
                    학습자가 적은 '이유'를 따져 보세요. 답이 맞았더라도 이유가 틀렸거나, 외운 문장만 있거나, 찍은 것처럼 보이면 그것이 허점입니다.
                    """);
        } else {
            prompt.append("""
                    이 꼬리질문에 대한 답변이 핵심을 정확히 설명했는지 판단해 correct에 적으세요. "모르겠다"나 질문과 무관한 답변은 false입니다.
                    """);
        }

        if (mustFinish) {
            prompt.append("이번이 마지막 단계입니다. followUpQuestion은 null로 두고 summary와 weakPoints를 작성하세요.\n");
        } else if (mustContinue) {
            prompt.append("""
                    이어서 꼬리질문 1단계를 만드세요. 학습자의 이유에서 가장 약한 지점을 골라 "왜 그런가?"를 한 단계 더 파고듭니다.
                    이유가 완벽했다면 같은 개념의 원리, 반례, 조건이 바뀌었을 때의 결과를 물으세요. summary와 weakPoints는 null로 둡니다.
                    """);
        } else {
            prompt.append(String.format("""
                    다음 중 하나를 고르세요.
                    (가) 아직 이해가 얕거나 틀린 지점이 있으면 꼬리질문 %d단계를 만듭니다. 방금 답변의 가장 약한 지점을 "왜?"로 더 파고들고, 앞선 질문과 겹치지 않아야 합니다. summary와 weakPoints는 null로 둡니다.
                    (나) 지금까지의 답변으로 원리까지 충분히 이해한 것이 확인되면 풀이를 끝냅니다. followUpQuestion은 null로 두고 summary와 weakPoints를 작성합니다.
                    """, step + 1));
        }

        prompt.append("""

                JSON 형식:
                {
                  "correct": true 또는 false,
                  "feedback": "채점 설명 2~4문장. 무엇이 맞았고 무엇이 틀렸는지 구체적으로",
                  "flaws": ["이유나 설명에서 발견한 허점을 한 문장씩, 0~3개"],
                  "followUpQuestion": "다음 꼬리질문 한 개(2문장 이내) 또는 null",
                  "summary": ["이 문제의 핵심 개념 요약, 정확히 3줄"] 또는 null,
                  "weakPoints": ["풀이 전체에서 학습자가 틀렸거나 설명하지 못한 지점, 없으면 빈 배열"] 또는 null,
                  "usedNotes": [근거로 삼은 참고 개념 노트 번호, 없으면 빈 배열]
                }
                """);

        return claude.askJson(system(t.exam()), prompt.toString(), GradeResult.class,
                result -> validateGrade(result, knownCorrect, mustContinue, mustFinish));
    }

    private static void appendTurn(StringBuilder prompt, Transcript.Turn turn) {
        if (turn.step() == 0) {
            prompt.append("학습자의 답: ").append(turn.answer()).append('\n');
            prompt.append("학습자의 이유: ").append(turn.reason()).append('\n');
        } else {
            prompt.append("꼬리질문 ").append(turn.step()).append("단계: ").append(turn.prompt()).append('\n');
            prompt.append("학습자의 답변: ").append(turn.answer()).append('\n');
        }
        if (turn.correct() != null) {
            prompt.append("채점: ").append(turn.correct() ? "맞음" : "틀림").append('\n');
        }
    }

    private static GradeResult validateGrade(GradeResult r, Boolean knownCorrect,
                                             boolean mustContinue, boolean mustFinish) {
        Boolean correct = knownCorrect != null ? knownCorrect : r.correct();
        if (correct == null || isBlank(r.feedback())) {
            throw new CoachException("채점 응답에 정답 여부 또는 설명이 없습니다.");
        }
        List<String> flaws = clean(r.flaws());
        boolean finish = mustFinish || (!mustContinue && !r.hasFollowUp());
        if (!finish) {
            if (!r.hasFollowUp()) {
                throw new CoachException("채점 응답에 꼬리질문이 없습니다.");
            }
            return new GradeResult(correct, r.feedback().trim(), flaws, r.followUpQuestion().trim(), null, null,
                    r.usedNotes());
        }
        List<String> summary = clean(r.summary());
        if (summary.size() < 3) {
            throw new CoachException("채점 응답의 핵심 개념 요약이 3줄이 아닙니다.");
        }
        return new GradeResult(correct, r.feedback().trim(), flaws, null,
                summary.subList(0, 3), clean(r.weakPoints()), r.usedNotes());
    }

    private static List<String> clean(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
