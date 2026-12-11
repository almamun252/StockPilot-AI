package bd.edu.diu.stockpilot.config;
import bd.edu.diu.stockpilot.infrastructure.demo.*;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.context.ConfigurableApplicationContext;
@Configuration
public class DemoConfiguration {
    @Bean public DemoEnvironment demoEnvironment(Environment env){return new DemoEnvironment(env);}
    @Bean(destroyMethod="close") public DemoDatabaseLease demoDatabaseLease(DemoEnvironment demo) throws Exception {return DemoDatabaseLease.acquire(demo);}
    @Bean(initMethod="initialize") public DemoDataInitializer demoDataInitializer(DemoEnvironment demo,ConfigurableApplicationContext context){return new DemoDataInitializer(demo,context);}
}
