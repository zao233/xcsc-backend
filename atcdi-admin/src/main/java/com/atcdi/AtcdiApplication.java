package com.atcdi;

import io.swagger.v3.oas.annotations.enums.SecuritySchemeIn;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

/**
 * 启动程序
 *
 * @author atcdi
 */
@SpringBootApplication(exclude = {DataSourceAutoConfiguration.class})
@SecurityScheme(name = "api_token", type = SecuritySchemeType.HTTP, scheme ="bearer", in = SecuritySchemeIn.HEADER)
public class AtcdiApplication {
    public static void main(String[] args) {
        SpringApplication.run(AtcdiApplication.class, args);
        System.out.println("...安徽交通设计启动成功!!! ... \n");
    }
}
