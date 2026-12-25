package com.aladdin.system;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 系统管理启动：" *
 * @author cles
 * @date 2026/05/08
 */
@SpringBootApplication(scanBasePackages = {"com.aladdin.system", "com.aladdin.common"})
@EnableDiscoveryClient
@EnableScheduling
@MapperScan({"com.aladdin.system.dao", "com.aladdin.system.pm.dao",
        "com.aladdin.system.oa.dao", "com.aladdin.system.wms.dao",
        "com.aladdin.system.mall.dao", "com.aladdin.system.property.dao",
        "com.aladdin.system.trade.dao", "com.aladdin.system.todo.dao"})
public class SystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(SystemApplication.class, args);
    }
}
