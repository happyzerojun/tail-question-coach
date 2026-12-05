package kr.sqldcoach.config;

import static kr.sqldcoach.domain.Exam.ENGINEER_PRACTICAL;
import static kr.sqldcoach.domain.Exam.ENGINEER_WRITTEN;
import static kr.sqldcoach.domain.Exam.SQLD;

import java.util.ArrayList;
import java.util.List;
import kr.sqldcoach.domain.Exam;
import kr.sqldcoach.domain.Topic;
import kr.sqldcoach.repo.TopicRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 시험별 과목과 세부 주제를 맞춘다. 없는 주제는 추가하고, 있는 주제는 과목 이름과 설명, 순서만 갱신한다.
 * 실기는 과목 대신 문제 유형(코드 출력 결과 예측, SQL, 용어 단답형)으로 묶는다.
 */
@Component
@Order(1)
public class TopicSeeder implements ApplicationRunner {

    private record Seed(Exam exam, int subject, String subjectName, String name, String description) {
    }

    private final TopicRepository topics;
    private final List<Seed> seeds = new ArrayList<>();

    public TopicSeeder(TopicRepository topics) {
        this.topics = topics;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        defineSqld();
        defineWritten();
        definePractical();
        for (int i = 0; i < seeds.size(); i++) {
            Seed s = seeds.get(i);
            int order = i + 1;
            topics.findByExamAndName(s.exam(), s.name()).ifPresentOrElse(
                    topic -> topic.describe(s.subject(), s.subjectName(), s.description(), order),
                    () -> topics.save(new Topic(s.exam(), s.subject(), s.subjectName(), s.name(), s.description(), order)));
        }
    }

    private void add(Exam exam, int subject, String subjectName, String name, String description) {
        seeds.add(new Seed(exam, subject, subjectName, name, description));
    }

    private void defineSqld() {
        String s1 = "1과목 데이터 모델링의 이해";
        add(SQLD, 1, s1, "엔터티·속성·관계", "엔터티의 특징과 분류, 속성의 종류, 관계의 차수와 선택성, ERD 표기");
        add(SQLD, 1, s1, "식별자", "주식별자의 특징, 본질·인조 식별자, 식별 관계와 비식별 관계");
        add(SQLD, 1, s1, "정규화", "함수 종속, 1~3차 정규형, 이상 현상, 정규화와 성능");
        add(SQLD, 1, s1, "반정규화와 성능", "반정규화 절차와 기법, 대량 데이터와 파티셔닝, 슈퍼타입·서브타입 변환");
        add(SQLD, 1, s1, "관계와 조인의 이해", "관계와 조인의 대응, 계층형·상호배타적 관계 모델");
        add(SQLD, 1, s1, "모델이 표현하는 트랜잭션", "트랜잭션의 단위와 필수·선택 관계, 원자성 보장");
        add(SQLD, 1, s1, "NULL 속성의 이해", "NULL의 의미, 연산과 집계 함수에서의 NULL 처리");
        String s2 = "2과목 SQL 기본 및 활용";
        add(SQLD, 2, s2, "SELECT와 WHERE 절", "연산자 우선순위, BETWEEN·IN·LIKE, NULL 비교, 논리 연산");
        add(SQLD, 2, s2, "내장 함수", "문자·숫자·날짜 함수, NVL·NULLIF·COALESCE, CASE와 DECODE");
        add(SQLD, 2, s2, "GROUP BY와 HAVING", "집계 함수와 NULL, GROUP BY 규칙, HAVING, SELECT 문 실행 순서");
        add(SQLD, 2, s2, "ORDER BY 절", "정렬 기준과 NULL 정렬 위치, 별칭·컬럼 번호 정렬");
        add(SQLD, 2, s2, "조인", "INNER·OUTER·CROSS·NATURAL JOIN, USING과 ON, 조인 결과 건수");
        add(SQLD, 2, s2, "서브쿼리", "단일 행·다중 행 서브쿼리, 연관 서브쿼리, EXISTS, 인라인 뷰, 스칼라 서브쿼리");
        add(SQLD, 2, s2, "집합 연산자", "UNION·UNION ALL·INTERSECT·MINUS의 중복 처리와 정렬");
        add(SQLD, 2, s2, "그룹 함수", "ROLLUP·CUBE·GROUPING SETS, GROUPING 함수, 소계와 총계 건수");
        add(SQLD, 2, s2, "윈도우 함수", "RANK·DENSE_RANK·ROW_NUMBER, PARTITION BY, 윈도우 프레임, LAG·LEAD");
        add(SQLD, 2, s2, "Top N 쿼리", "ROWNUM의 동작, 인라인 뷰와 정렬, TOP·FETCH FIRST");
        add(SQLD, 2, s2, "계층형 질의", "START WITH·CONNECT BY PRIOR, 순방향·역방향 전개, LEVEL, 셀프 조인");
        add(SQLD, 2, s2, "PIVOT·UNPIVOT과 정규 표현식", "행과 열의 전환, REGEXP 함수와 메타 문자");
        add(SQLD, 2, s2, "DML", "INSERT·UPDATE·DELETE·MERGE, 제약 조건 위반과 참조 무결성 동작");
        add(SQLD, 2, s2, "트랜잭션(TCL)", "COMMIT·ROLLBACK·SAVEPOINT, 트랜잭션의 특성(ACID), 격리성과 이상 현상, DDL 자동 커밋");
        add(SQLD, 2, s2, "DDL과 제약 조건", "CREATE·ALTER·DROP·TRUNCATE, PK·UK·FK·CHECK·NOT NULL, 참조 동작");
        add(SQLD, 2, s2, "DCL", "GRANT·REVOKE, ROLE, 권한 전파");
        add(SQLD, 2, s2, "인덱스", "B-Tree 인덱스의 구조, 인덱스를 타지 못하는 조건, 스캔 방식, 인덱스와 DML 성능");
    }

    private void defineWritten() {
        String s1 = "1과목 소프트웨어 설계";
        add(ENGINEER_WRITTEN, 1, s1, "요구사항 분석과 UML", "요구사항 개발 절차, 기능·비기능 요구사항, UML 다이어그램의 종류와 관계 표기");
        add(ENGINEER_WRITTEN, 1, s1, "소프트웨어 아키텍처와 디자인 패턴", "아키텍처 패턴, 모듈의 결합도와 응집도, GoF 디자인 패턴의 분류");
        add(ENGINEER_WRITTEN, 1, s1, "객체지향 설계", "클래스와 객체, 캡슐화·상속·다형성, 객체지향 설계 원칙(SOLID)");
        add(ENGINEER_WRITTEN, 1, s1, "인터페이스 설계", "시스템 연계 방식, 미들웨어의 종류, 인터페이스 요구사항 검증");
        String s2 = "2과목 소프트웨어 개발";
        add(ENGINEER_WRITTEN, 2, s2, "자료구조", "스택·큐·덱, 트리 순회, 그래프, 해싱");
        add(ENGINEER_WRITTEN, 2, s2, "정렬과 탐색 알고리즘", "선택·삽입·버블·퀵·병합·힙 정렬의 동작과 시간 복잡도, 이진 탐색");
        add(ENGINEER_WRITTEN, 2, s2, "소프트웨어 테스트", "화이트박스·블랙박스 테스트, 테스트 단계(V 모델), 통합 테스트 방식, 테스트 오라클");
        add(ENGINEER_WRITTEN, 2, s2, "형상 관리와 빌드", "형상 관리 절차, 버전 관리 도구, 빌드 자동화, 소프트웨어 패키징과 DRM");
        String s3 = "3과목 데이터베이스 구축";
        add(ENGINEER_WRITTEN, 3, s3, "관계형 모델과 정규화", "키의 종류, 무결성 제약, 관계 대수, 정규화 단계와 이상 현상");
        add(ENGINEER_WRITTEN, 3, s3, "SQL 활용", "DDL·DML·DCL, 조인과 서브쿼리, 뷰, 집계와 그룹");
        add(ENGINEER_WRITTEN, 3, s3, "트랜잭션과 병행 제어", "ACID, 로킹과 2단계 로킹, 교착 상태, 회복 기법");
        add(ENGINEER_WRITTEN, 3, s3, "물리 데이터베이스 설계", "인덱스, 파티셔닝, 분산 데이터베이스의 투명성, 접근 통제");
        String s4 = "4과목 프로그래밍 언어 활용";
        add(ENGINEER_WRITTEN, 4, s4, "프로그래밍 언어 기초", "C·Java·Python의 자료형과 연산자, 제어문, 포인터와 배열, 코드 실행 결과");
        add(ENGINEER_WRITTEN, 4, s4, "운영체제", "프로세스 상태, CPU 스케줄링, 페이지 교체 알고리즘, 교착 상태의 조건");
        add(ENGINEER_WRITTEN, 4, s4, "네트워크 기초", "OSI 7계층, TCP와 UDP, IP 주소와 서브네팅, 주요 프로토콜");
        String s5 = "5과목 정보시스템 구축 관리";
        add(ENGINEER_WRITTEN, 5, s5, "개발 방법론과 비용 산정", "생명주기 모델, 애자일, COCOMO와 기능 점수, 일정 관리(CPM·PERT)");
        add(ENGINEER_WRITTEN, 5, s5, "정보 보안", "보안의 3요소, 대칭키·비대칭키 암호와 해시, 인증과 접근 통제 모델");
        add(ENGINEER_WRITTEN, 5, s5, "보안 공격과 대응", "서비스 거부 공격, 입력값 검증 취약점, 악성 코드, 보안 솔루션");
    }

    private void definePractical() {
        String s1 = "코드 출력 결과 예측";
        add(ENGINEER_PRACTICAL, 1, s1, "C 언어", "포인터와 배열, 문자열, 구조체, 재귀 함수, 비트 연산의 출력 결과");
        add(ENGINEER_PRACTICAL, 1, s1, "Java", "상속과 오버라이딩, 생성자 호출 순서, static, 문자열 비교의 출력 결과");
        add(ENGINEER_PRACTICAL, 1, s1, "Python", "리스트 슬라이싱, 딕셔너리와 집합, 문자열 처리, 람다와 컴프리헨션의 출력 결과");
        String s2 = "SQL 작성·결과";
        add(ENGINEER_PRACTICAL, 2, s2, "SQL 작성", "조건에 맞는 SELECT·INSERT·UPDATE·DELETE, GROUP BY와 HAVING, DDL 작성");
        add(ENGINEER_PRACTICAL, 2, s2, "SQL 결과 예측", "조인, 집계 함수와 NULL, DISTINCT, 서브쿼리의 실행 결과 쓰기");
        String s3 = "용어 단답형";
        add(ENGINEER_PRACTICAL, 3, s3, "디자인 패턴", "GoF 디자인 패턴의 생성·구조·행위 분류와 각 패턴의 목적");
        add(ENGINEER_PRACTICAL, 3, s3, "테스트 기법", "화이트박스·블랙박스 기법, 커버리지, 테스트 단계, 스텁과 드라이버");
        add(ENGINEER_PRACTICAL, 3, s3, "보안 공격", "서비스 거부 공격의 종류, 스니핑·스푸핑, SQL 삽입, XSS, 악성 코드");
        add(ENGINEER_PRACTICAL, 3, s3, "네트워크", "OSI 계층별 장비와 프로토콜, 라우팅 프로토콜, 주소 변환");
        add(ENGINEER_PRACTICAL, 3, s3, "정규화", "이상 현상, 함수 종속, 정규형 단계별 조건, 반정규화");
    }
}
