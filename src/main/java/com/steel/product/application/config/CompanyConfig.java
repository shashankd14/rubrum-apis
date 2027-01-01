package com.steel.product.application.config;

import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.repository.config.BootstrapMode;

import com.steel.product.application.company.CompanyInterceptor;
import com.steel.product.application.company.CompanyRepository;

/** Makes every repository and every Hibernate save/update company aware. */
@Configuration
@EnableJpaRepositories(basePackages = "com.steel.product", repositoryBaseClass = CompanyRepository.class, bootstrapMode = BootstrapMode.DEFERRED)
public class CompanyConfig {

	@Bean
	public HibernatePropertiesCustomizer companyInterceptorCustomizer() {
		return properties -> properties.put("hibernate.session_factory.interceptor", new CompanyInterceptor());
	}
}
