package com.festix.festix.common.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 시간 의존 로직(티켓 오픈 판단 등)이 테스트에서 시각을 고정할 수 있도록
 * {@link Clock}을 빈으로 주입한다. 기존 {@code LocalDateTime.now()} 호출은 그대로 둔다.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
