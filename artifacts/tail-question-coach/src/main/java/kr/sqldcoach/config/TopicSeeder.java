package kr.sqldcoach.config;

import java.util.List;
import kr.sqldcoach.domain.Topic;
import kr.sqldcoach.repo.TopicRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 주제 테이블이 비어 있으면 SQLD 과목별 세부 주제를 넣는다. */
@Component
public class TopicSeeder implements ApplicationRunner {

    private final TopicRepository topics;

    public TopicSeeder(TopicRepository topics) {
        this.topics = topics;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (topics.count() > 0) {
            return;
        }
        topics.saveAll(List.of(
                new Topic(1, "엔터티·속성·관계", "엔터티의 특징과 분류, 속성의 종류, 관계의 차수와 선택성, ERD 표기", 1),
                new Topic(1, "식별자", "주식별자의 특징, 본질·인조 식별자, 식별 관계와 비식별 관계", 2),
                new Topic(1, "정규화", "함수 종속, 1~3차 정규형, 이상 현상, 정규화와 성능", 3),
                new Topic(1, "반정규화와 성능", "반정규화 절차와 기법, 대량 데이터와 파티셔닝, 슈퍼타입·서브타입 변환", 4),
                new Topic(1, "관계와 조인의 이해", "관계와 조인의 대응, 계층형·상호배타적 관계 모델", 5),
                new Topic(1, "모델이 표현하는 트랜잭션", "트랜잭션의 단위와 필수·선택 관계, 원자성 보장", 6),
                new Topic(1, "NULL 속성의 이해", "NULL의 의미, 연산과 집계 함수에서의 NULL 처리", 7),
                new Topic(2, "SELECT와 WHERE 절", "연산자 우선순위, BETWEEN·IN·LIKE, NULL 비교, 논리 연산", 1),
                new Topic(2, "내장 함수", "문자·숫자·날짜 함수, NVL·NULLIF·COALESCE, CASE와 DECODE", 2),
                new Topic(2, "GROUP BY와 HAVING", "집계 함수와 NULL, GROUP BY 규칙, HAVING, SELECT 문 실행 순서", 3),
                new Topic(2, "ORDER BY 절", "정렬 기준과 NULL 정렬 위치, 별칭·컬럼 번호 정렬", 4),
                new Topic(2, "조인", "INNER·OUTER·CROSS·NATURAL JOIN, USING과 ON, 조인 결과 건수", 5),
                new Topic(2, "서브쿼리", "단일 행·다중 행 서브쿼리, 연관 서브쿼리, EXISTS, 인라인 뷰, 스칼라 서브쿼리", 6),
                new Topic(2, "집합 연산자", "UNION·UNION ALL·INTERSECT·MINUS의 중복 처리와 정렬", 7),
                new Topic(2, "그룹 함수", "ROLLUP·CUBE·GROUPING SETS, GROUPING 함수, 소계와 총계 건수", 8),
                new Topic(2, "윈도우 함수", "RANK·DENSE_RANK·ROW_NUMBER, PARTITION BY, 윈도우 프레임, LAG·LEAD", 9),
                new Topic(2, "Top N 쿼리", "ROWNUM의 동작, 인라인 뷰와 정렬, TOP·FETCH FIRST", 10),
                new Topic(2, "계층형 질의", "START WITH·CONNECT BY PRIOR, 순방향·역방향 전개, LEVEL, 셀프 조인", 11),
                new Topic(2, "PIVOT·UNPIVOT과 정규 표현식", "행과 열의 전환, REGEXP 함수와 메타 문자", 12),
                new Topic(2, "DML", "INSERT·UPDATE·DELETE·MERGE, 제약 조건 위반과 참조 무결성 동작", 13),
                new Topic(2, "트랜잭션(TCL)", "COMMIT·ROLLBACK·SAVEPOINT, 트랜잭션의 특성(ACID), 격리성과 이상 현상, DDL 자동 커밋", 14),
                new Topic(2, "DDL과 제약 조건", "CREATE·ALTER·DROP·TRUNCATE, PK·UK·FK·CHECK·NOT NULL, 참조 동작", 15),
                new Topic(2, "DCL", "GRANT·REVOKE, ROLE, 권한 전파", 16),
                new Topic(2, "인덱스", "B-Tree 인덱스의 구조, 인덱스를 타지 못하는 조건, 스캔 방식, 인덱스와 DML 성능", 17)));
    }
}
