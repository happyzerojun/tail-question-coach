package kr.sqldcoach.config;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Replit 내장 PostgreSQL은 DATABASE_URL(postgresql://user:pass@host/db) 형식으로 주어진다.
 * JDBC가 읽을 수 있는 형태로 바꿔서 커넥션 풀을 만든다.
 */
@Configuration
public class DataSourceConfig {

    @Bean
    public DataSource dataSource(
            @Value("${DATABASE_URL:}") String databaseUrl,
            @Value("${spring.datasource.hikari.maximum-pool-size:5}") int poolSize) {
        if (databaseUrl.isBlank()) {
            throw new IllegalStateException("DATABASE_URL 환경 변수가 필요합니다.");
        }
        URI uri = URI.create(databaseUrl.replaceFirst("^postgres(ql)?://", "http://"));
        String jdbcUrl = "jdbc:postgresql://" + uri.getHost()
                + (uri.getPort() > 0 ? ":" + uri.getPort() : "")
                + uri.getRawPath()
                + (uri.getRawQuery() != null ? "?" + uri.getRawQuery() : "");

        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(jdbcUrl);
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            String[] parts = userInfo.split(":", 2);
            dataSource.setUsername(URLDecoder.decode(parts[0], StandardCharsets.UTF_8));
            if (parts.length > 1) {
                dataSource.setPassword(URLDecoder.decode(parts[1], StandardCharsets.UTF_8));
            }
        }
        dataSource.setMaximumPoolSize(poolSize);
        return dataSource;
    }
}
