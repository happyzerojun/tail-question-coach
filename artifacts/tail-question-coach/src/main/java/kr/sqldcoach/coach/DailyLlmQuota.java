package kr.sqldcoach.coach;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 하루 AI 호출 상한. 공개 데모에서 방문자가 무료 한도를 한 번에 다 쓰지 않게 막는다.
 *
 * <p>개수는 DB에 둔다. 무료 호스팅은 잠들었다 깨면서 프로세스가 다시 뜨므로 메모리 카운터는 매번 0이 된다.
 * 예약은 문장 하나(INSERT ... ON CONFLICT DO UPDATE ... WHERE calls &lt; limit)로 처리한다.
 * 같은 날짜 행을 동시에 갱신하면 행 잠금으로 줄을 서고, 조건을 통과한 요청만 1을 더하므로
 * 동시에 몰려도 상한을 넘지 않는다. 트랜잭션 밖(자동 커밋)에서 바로 확정한다.
 *
 * <p>날짜는 미국 태평양 시간 기준이다. Gemini 무료 한도의 하루가 그 시간 자정에 바뀐다.
 * 호출이 실패해도 예약은 돌려주지 않는다. 실패한 요청도 제공자 쪽에서 셀 수 있어 보수적으로 잡는다.
 */
@Component
public class DailyLlmQuota {

    static final String EXHAUSTED_MESSAGE =
            "오늘 준비된 AI 사용량을 모두 썼습니다. 내일 다시 시도해 주세요. (공개 데모라 하루 사용 횟수를 제한하고 있습니다)";
    private static final ZoneId QUOTA_ZONE = ZoneId.of("America/Los_Angeles");

    private final JdbcTemplate jdbc;
    private final int dailyLimit;
    private final Clock clock;

    @Autowired
    public DailyLlmQuota(JdbcTemplate jdbc, @Value("${coach.llm.daily-limit:0}") int dailyLimit) {
        this(jdbc, dailyLimit, Clock.systemUTC());
    }

    DailyLlmQuota(JdbcTemplate jdbc, int dailyLimit, Clock clock) {
        this.jdbc = jdbc;
        this.dailyLimit = dailyLimit;
        this.clock = clock;
    }

    /** 0 이하면 제한 없음. */
    public boolean enabled() {
        return dailyLimit > 0;
    }

    /** 한 건을 예약한다. 상한에 닿았으면 LlmUnavailableException. */
    public void reserve() {
        if (!enabled()) {
            return;
        }
        List<Integer> updated = jdbc.queryForList("""
                insert into llm_daily_usage (usage_date, calls) values (?, 1)
                on conflict (usage_date) do update set calls = llm_daily_usage.calls + 1
                where llm_daily_usage.calls < ?
                returning calls
                """, Integer.class, today(), dailyLimit);
        if (updated.isEmpty()) {
            throw new LlmUnavailableException(EXHAUSTED_MESSAGE);
        }
    }

    /** 오늘 남은 횟수. 제한이 없으면 -1. */
    public int remainingToday() {
        if (!enabled()) {
            return -1;
        }
        List<Integer> used = jdbc.queryForList(
                "select calls from llm_daily_usage where usage_date = ?", Integer.class, today());
        return Math.max(0, dailyLimit - (used.isEmpty() ? 0 : used.get(0)));
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(QUOTA_ZONE));
    }
}
