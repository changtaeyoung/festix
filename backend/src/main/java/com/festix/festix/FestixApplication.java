package com.festix.festix;

import com.festix.festix.domain.payment.config.PaymentSafetyNetProperties;
import com.festix.festix.domain.reservation.config.ReservationProperties;
import com.festix.festix.security.JwtProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties({ReservationProperties.class, PaymentSafetyNetProperties.class, JwtProperties.class})
public class FestixApplication {

	public static void main(String[] args) {
		SpringApplication.run(FestixApplication.class, args);
	}

}
