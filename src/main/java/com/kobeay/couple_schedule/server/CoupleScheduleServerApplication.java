package com.kobeay.couple_schedule.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class CoupleScheduleServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(CoupleScheduleServerApplication.class, args);
	}
}