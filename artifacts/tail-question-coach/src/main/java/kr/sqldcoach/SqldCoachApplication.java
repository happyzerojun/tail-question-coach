package kr.sqldcoach;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class SqldCoachApplication {

    public static void main(String[] args) {
        // 화면에 보이는 날짜와 시간은 한국 시간으로 표시한다.
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
        SpringApplication.run(SqldCoachApplication.class, args);
    }
}
