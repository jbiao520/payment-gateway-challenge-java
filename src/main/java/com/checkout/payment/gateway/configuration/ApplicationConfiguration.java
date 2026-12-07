package com.checkout.payment.gateway.configuration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableConfigurationProperties(ApplicationConfiguration.BankHttpProperties.class)
public class ApplicationConfiguration {

  @Bean
  public RestTemplate restTemplate(RestTemplateBuilder builder, BankHttpProperties bank) {
    return builder
        .setConnectTimeout(bank.connectTimeout())
        .setReadTimeout(bank.readTimeout())
        .build();
  }

  @ConfigurationProperties("bank")
  public record BankHttpProperties(Duration connectTimeout, Duration readTimeout) {}
}
